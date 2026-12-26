import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.UIManager;
import javax.swing.plaf.ComponentUI;
import javax.swing.plaf.basic.BasicButtonUI;

public class Program {
    public static class FlatButtonUI extends BasicButtonUI {
        public static ComponentUI /*|*/createUI(JComponent button) {
            return new FlatButtonUI();
        }
    }

    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        UIManager.put("ButtonUI", FlatButtonUI.class.getName());
        UIManager.put(FlatButtonUI.class.getName(), FlatButtonUI.class);
        if (!(new JButton().getUI() instanceof FlatButtonUI)) {
            throw new AssertionError();
        }
    }
}
