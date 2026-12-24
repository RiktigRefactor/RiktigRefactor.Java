package io.github.riktigrefactor.java.agent;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Makes one method of a class call the {@link Recorder} first. The method gets another name, and a new one with its
 * name calls the recorder and then the old one, so no existing code is changed.
 */
final class MethodHook {
    private static final String RECORDER = "io/github/riktigrefactor/java/agent/Recorder";
    private static final String NEW_NAME_OF_THE_OLD_METHOD = "riktig$recorded";

    private static final int UTF8 = 1;
    private static final int CLASS = 7;
    private static final int METHOD_REFERENCE = 10;
    private static final int NAME_AND_TYPE = 12;

    /** JavacTool.getTask(out, fileManager, listener, options, classes, compilationUnits, context). */
    static final MethodHook ON_TASK = new MethodHook(
            "getTask",
            "(Ljava/io/Writer;Ljavax/tools/JavaFileManager;Ljavax/tools/DiagnosticListener;Ljava/lang/Iterable;"
                    + "Ljava/lang/Iterable;Ljava/lang/Iterable;Lcom/sun/tools/javac/util/Context;)"
                    + "Lcom/sun/source/util/JavacTask;",
            7,
            "task",
            "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V",
            new int[] {2, 4, 6});

    /** Main.compile(arguments, context). */
    static final MethodHook ON_COMMAND_LINE = new MethodHook(
            "compile",
            "([Ljava/lang/String;Lcom/sun/tools/javac/util/Context;)Lcom/sun/tools/javac/main/Main$Result;",
            2,
            "commandLine",
            "(Ljava/lang/Object;)V",
            new int[] {1});

    /** DefaultRepositoryEventDispatcher.dispatch(event), which every file that Maven looks up goes through. */
    static final MethodHook ON_REPOSITORY_EVENT = new MethodHook(
            "dispatch",
            "(Lorg/eclipse/aether/RepositoryEvent;)V",
            1,
            "repositoryEvent",
            "(Ljava/lang/Object;)V",
            new int[] {1});

    private final String method;
    private final String descriptor;
    private final int parameters;
    private final String recorderMethod;
    private final String recorderDescriptor;
    private final int[] recorded;

    /** @param recorded the numbers of the parameters that the recorder gets */
    private MethodHook(
            String method,
            String descriptor,
            int parameters,
            String recorderMethod,
            String recorderDescriptor,
            int[] recorded) {
        this.method = method;
        this.descriptor = descriptor;
        this.parameters = parameters;
        this.recorderMethod = recorderMethod;
        this.recorderDescriptor = recorderDescriptor;
        this.recorded = recorded;
    }

    byte[] addTo(byte[] classFile) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(classFile));
        in.skipBytes(8);
        int constants = in.readUnsignedShort();
        String[] texts = new String[constants];
        for (int i = 1; i < constants; i++) {
            int tag = in.readUnsignedByte();
            if (tag == UTF8) {
                texts[i] = in.readUTF();
            } else {
                in.skipBytes(sizeOfConstant(tag));
                if (tag == 5 || tag == 6) {
                    // A long or double takes two places.
                    i++;
                }
            }
        }
        int endOfConstants = classFile.length - in.available();
        in.skipBytes(2);
        int thisClass = in.readUnsignedShort();
        in.skipBytes(2);
        in.skipBytes(2 * in.readUnsignedShort());
        skipMembers(in, in.readUnsignedShort());
        int startOfMethods = classFile.length - in.available();
        int methods = in.readUnsignedShort();
        int access = 0;
        int nameAt = -1;
        for (int i = 0; i < methods; i++) {
            int start = classFile.length - in.available();
            int flags = in.readUnsignedShort();
            String name = texts[in.readUnsignedShort()];
            String type = texts[in.readUnsignedShort()];
            skipAttributes(in);
            if (method.equals(name) && descriptor.equals(type)) {
                access = flags;
                nameAt = start + 2;
            }
        }
        if (nameAt < 0) {
            throw new IOException("No method " + method + descriptor);
        }
        int endOfMethods = classFile.length - in.available();

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        int oldName = constants;
        int name = constants + 1;
        int type = constants + 2;
        int oldNameAndType = constants + 3;
        int oldMethod = constants + 4;
        int recorderName = constants + 5;
        int recorderClass = constants + 6;
        int recorderMethodName = constants + 7;
        int recorderMethodType = constants + 8;
        int recorderNameAndType = constants + 9;
        int recorderReference = constants + 10;
        int code = constants + 11;

        out.write(classFile, 0, 8);
        out.writeShort(constants + 12);
        out.write(classFile, 10, endOfConstants - 10);
        writeText(out, NEW_NAME_OF_THE_OLD_METHOD);
        writeText(out, method);
        writeText(out, descriptor);
        writePair(out, NAME_AND_TYPE, oldName, type);
        writePair(out, METHOD_REFERENCE, thisClass, oldNameAndType);
        writeText(out, RECORDER);
        out.writeByte(CLASS);
        out.writeShort(recorderName);
        writeText(out, recorderMethod);
        writeText(out, recorderDescriptor);
        writePair(out, NAME_AND_TYPE, recorderMethodName, recorderMethodType);
        writePair(out, METHOD_REFERENCE, recorderClass, recorderNameAndType);
        writeText(out, "Code");

        out.write(classFile, endOfConstants, startOfMethods - endOfConstants);
        out.writeShort(methods + 1);
        out.write(classFile, startOfMethods + 2, nameAt - startOfMethods - 2);
        out.writeShort(oldName);
        out.write(classFile, nameAt + 2, endOfMethods - nameAt - 2);

        out.writeShort(access);
        out.writeShort(name);
        out.writeShort(type);
        out.writeShort(1);
        byte[] instructions = instructions(recorderReference, oldMethod);
        out.writeShort(code);
        out.writeInt(12 + instructions.length);
        out.writeShort(parameters + 1);
        out.writeShort(parameters + 1);
        out.writeInt(instructions.length);
        out.write(instructions);
        out.writeShort(0);
        out.writeShort(0);

        out.write(classFile, endOfMethods, classFile.length - endOfMethods);
        return bytes.toByteArray();
    }

    /** Every parameter, and the result if there is one, is a reference. */
    private byte[] instructions(int recorderReference, int oldMethod) throws IOException {
        int loadReference = 0x19;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        for (int parameter : recorded) {
            out.writeByte(loadReference);
            out.writeByte(parameter);
        }
        int invokeStatic = 0xb8;
        out.writeByte(invokeStatic);
        out.writeShort(recorderReference);
        for (int parameter = 0; parameter <= parameters; parameter++) {
            out.writeByte(loadReference);
            out.writeByte(parameter);
        }
        int invokeVirtual = 0xb6;
        out.writeByte(invokeVirtual);
        out.writeShort(oldMethod);
        int returnReference = 0xb0;
        int returnNothing = 0xb1;
        out.writeByte(descriptor.endsWith("V") ? returnNothing : returnReference);
        return bytes.toByteArray();
    }

    private static void writeText(DataOutputStream out, String text) throws IOException {
        out.writeByte(UTF8);
        out.writeUTF(text);
    }

    private static void writePair(DataOutputStream out, int tag, int first, int second) throws IOException {
        out.writeByte(tag);
        out.writeShort(first);
        out.writeShort(second);
    }

    private static int sizeOfConstant(int tag) throws IOException {
        switch (tag) {
            case CLASS:
            case 8:
            case 16:
            case 19:
            case 20:
                return 2;
            case 15:
                return 3;
            case 3:
            case 4:
            case 9:
            case METHOD_REFERENCE:
            case 11:
            case NAME_AND_TYPE:
            case 17:
            case 18:
                return 4;
            case 5:
            case 6:
                return 8;
            default:
                throw new IOException("Unknown constant " + tag);
        }
    }

    private static void skipMembers(DataInputStream in, int count) throws IOException {
        for (int i = 0; i < count; i++) {
            in.skipBytes(6);
            skipAttributes(in);
        }
    }

    private static void skipAttributes(DataInputStream in) throws IOException {
        int count = in.readUnsignedShort();
        for (int i = 0; i < count; i++) {
            in.skipBytes(2);
            in.skipBytes(in.readInt());
        }
    }
}
