package elevators.ui;

import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.awt.KeyboardFocusManager;
import java.awt.event.WindowEvent;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

/**
 * The window of the graphical interface: puts a {@link DestinationPanel}
 * in a frame, passes it the keys of the computer's keyboard, and asks for
 * confirmation before the Exit button closes the program.
 *
 * <p>Everything here runs on the Swing event dispatch thread. The calls to
 * the service run on worker threads ({@link SwingWorkerCaller}) and the
 * pauses with Swing timers ({@link SwingTimerScheduler}), so the window
 * always answers, even while the central system does not.
 *
 * <p>Only this class needs a screen, so it is the only part of the window
 * that the unit tests do not run; it holds no decisions about elevators.
 */
public final class SwingUserInterface {

  /** The question of the confirmation that Exit asks. */
  static final String EXIT_QUESTION = "Close the elevator interface?";

  private static final String YES = "Yes";

  private static final String NO = "No";

  private SwingUserInterface() {
  }

  /**
   * Opens the window for one installation floor and returns at once.
   * Closing the window ends the program.
   *
   * @param floor The installation floor of the window.
   * @param building The building's floor bounds.
   * @param service The service that assigns elevators.
   * @throws HeadlessException If there is no screen to show it on.
   */
  public static void open(final int floor,
                          final BuildingConfiguration building,
                          final AssignmentService service) {
    if (GraphicsEnvironment.isHeadless()) {
      throw new HeadlessException("There is no screen to show the window.");
    }
    SwingUtilities.invokeLater(() -> show(floor, building, service));
  }

  /** Builds and shows the window. Runs on the event dispatch thread. */
  private static void show(final int floor,
                           final BuildingConfiguration building,
                           final AssignmentService service) {
    final JFrame frame = new JFrame("Elevator - floor " + floor);
    // Closing the window ends the program, as "quit" does in the console.
    frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
    final DestinationPanel panel = new DestinationPanel(
        frame.getContentPane(), floor, building, service,
        new SwingWorkerCaller(), new SwingTimerScheduler(),
        () -> confirmExit(frame));
    // The keys of the computer's keyboard, wherever the focus is in this
    // window; not while another one, such as the confirmation, is active.
    KeyboardFocusManager.getCurrentKeyboardFocusManager()
        .addKeyEventDispatcher(event -> frame.isActive()
            && panel.typed(event));
    frame.pack();
    frame.setLocationRelativeTo(null);
    frame.setVisible(true);
  }

  /**
   * Asks whether to close the program and, on Yes, closes the window as
   * its close button does, which ends the program with exit code 0.
   * No is the default answer, so an Enter pressed by mistake keeps the
   * station running.
   */
  private static void confirmExit(final JFrame frame) {
    final String[] answers = {YES, NO};
    final int answer = JOptionPane.showOptionDialog(frame, EXIT_QUESTION,
        DestinationPanel.EXIT_KEY, JOptionPane.YES_NO_OPTION,
        JOptionPane.QUESTION_MESSAGE, null, answers, NO);
    if (answer == JOptionPane.YES_OPTION) {
      frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING));
    }
  }
}
