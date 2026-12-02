package elevators.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;

/**
 * The contents of the window: a keypad to type the destination on, the
 * destination typed, the letter of the elevator to take and a message
 * line.
 *
 * <p>This class only draws: what a key press does and what is shown is
 * decided by a {@link DestinationScreen}, which the panel redraws from
 * after every change. The keys of the computer's keyboard work too, through
 * {@link #typed}: the digits, Backspace and Enter.
 *
 * <p>An Exit button, apart from the keypad, asks to close the program, as
 * "quit" does in the console. What it then does is up to the window, which
 * asks the user to confirm first. It works even while the keypad is off,
 * so the program can always be closed.
 *
 * <p>It holds no window, only components, which can be made without a
 * screen. So the unit tests build it in a plain container, press its
 * buttons and read its labels, without opening anything.
 * {@link SwingUserInterface} puts it in the window.
 *
 * <p>Not thread-safe: in the window everything here runs on the Swing
 * event dispatch thread.
 */
final class DestinationPanel {

  /** Name of the label with the line at the top. */
  static final String TITLE_NAME = "title";

  /** Name of the label with the destination typed. */
  static final String ENTRY_NAME = "entry";

  /** Name of the label with the elevator letter. */
  static final String ELEVATOR_NAME = "elevator";

  /** Name of the text with the message for the user. */
  static final String MESSAGE_NAME = "message";

  /** Text of the key that removes the last digit. */
  static final String DELETE_KEY = "Del";

  /** Text of the key that asks for an elevator. */
  static final String CALL_KEY = "Go";

  /** Text of the button that asks to close the program. */
  static final String EXIT_KEY = "Exit";

  /** Keeps an empty label as high as a filled one. */
  static final String EMPTY_LABEL = " ";

  private static final int GAP = 12;

  private static final int TITLE_FONT_SIZE = 16;

  private static final int ENTRY_FONT_SIZE = 40;

  private static final int KEY_FONT_SIZE = 28;

  private static final int ELEVATOR_FONT_SIZE = 120;

  private static final int MESSAGE_FONT_SIZE = 18;

  private static final int EXIT_FONT_SIZE = 14;

  private static final int KEYPAD_ROWS = 4;

  private static final int KEYPAD_COLUMNS = 3;

  private static final int MESSAGE_ROWS = 2;

  private static final int MESSAGE_COLUMNS = 24;

  private static final int LARGEST_DIGIT = 9;

  private final DestinationScreen screen;

  /** Everything the panel draws; the cursor is set on it. */
  private final JPanel root = new JPanel(new BorderLayout(GAP, GAP));

  private final JLabel entryLabel = new JLabel(EMPTY_LABEL);

  private final JLabel elevatorLabel = new JLabel(EMPTY_LABEL);

  private final JTextArea messageArea =
      new JTextArea(MESSAGE_ROWS, MESSAGE_COLUMNS);

  private final List<JButton> keys = new ArrayList<>();

  /**
   * Builds the panel into the given container.
   *
   * @param target Where the panel is added, e.g. a window's content pane.
   *     It is not kept.
   * @param floor The installation floor.
   * @param building The building's floor bounds.
   * @param service The service that assigns elevators.
   * @param caller Runs the calls to the service.
   * @param scheduler Runs the status checks and the clearing later.
   * @param onExit Run when the Exit button is clicked.
   */
  DestinationPanel(final Container target, final int floor,
                   final BuildingConfiguration building,
                   final AssignmentService service,
                   final BackgroundCaller caller,
                   final Scheduler scheduler,
                   final Runnable onExit) {
    this.screen = new DestinationScreen(
        floor, building, service, caller, scheduler, this::refresh);

    final JLabel titleLabel =
        new JLabel(screen.title(), SwingConstants.CENTER);
    titleLabel.setName(TITLE_NAME);
    titleLabel.setFont(font(TITLE_FONT_SIZE));

    final JPanel center = new JPanel();
    center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
    center.add(centered(styledEntry()));
    center.add(Box.createVerticalStrut(GAP));
    center.add(centered(keypad()));
    center.add(Box.createVerticalStrut(GAP));
    center.add(centered(styledElevator()));
    center.add(centered(styledMessage()));

    root.setBorder(BorderFactory.createEmptyBorder(GAP, GAP, GAP, GAP));
    root.add(titleLabel, BorderLayout.NORTH);
    root.add(center, BorderLayout.CENTER);
    root.add(exitBar(onExit), BorderLayout.SOUTH);
    target.add(root);
    refresh();
  }

  /**
   * Serves a key typed on the computer's keyboard: a digit, Backspace or
   * Enter. The window passes it every key event, wherever the focus is.
   *
   * @param event A key event.
   * @return True if the key was used, so no component gets it as well.
   */
  boolean typed(final KeyEvent event) {
    if (event.getID() != KeyEvent.KEY_TYPED) {
      return false;
    }
    final char key = event.getKeyChar();
    if (key >= '0' && key <= '9') {
      screen.pressDigit(key - '0');
      return true;
    }
    if (key == '\b') {
      screen.pressDelete();
      return true;
    }
    if (key == '\n') {
      screen.pressCall();
      return true;
    }
    return false;
  }

  /** Redraws the panel from the screen; told after every change. */
  private void refresh() {
    entryLabel.setText(orEmptyLabel(screen.entry()));
    elevatorLabel.setText(orEmptyLabel(screen.elevator()));
    messageArea.setText(screen.message());
    final boolean enabled = screen.isInputEnabled();
    for (final JButton key : keys) {
      key.setEnabled(enabled);
    }
    root.setCursor(enabled
        ? Cursor.getDefaultCursor()
        : Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
  }

  private JPanel keypad() {
    final JPanel keypad = new JPanel(
        new GridLayout(KEYPAD_ROWS, KEYPAD_COLUMNS, GAP / 2, GAP / 2));
    for (int digit = 1; digit <= LARGEST_DIGIT; digit++) {
      keypad.add(digitKey(digit));
    }
    keypad.add(key(DELETE_KEY, screen::pressDelete));
    keypad.add(digitKey(0));
    keypad.add(key(CALL_KEY, screen::pressCall));
    return keypad;
  }

  /**
   * Builds the Exit button, at the bottom right, apart from the keypad.
   * It is not one of the keys, so it is never turned off.
   */
  private static JPanel exitBar(final Runnable onExit) {
    final JButton exit = new JButton(EXIT_KEY);
    exit.setFont(font(EXIT_FONT_SIZE));
    exit.setFocusable(false);
    exit.addActionListener(event -> onExit.run());
    final JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
    bar.add(exit);
    return bar;
  }

  private JButton digitKey(final int digit) {
    return key(String.valueOf(digit), () -> screen.pressDigit(digit));
  }

  private JButton key(final String label, final Runnable action) {
    final JButton key = new JButton(label);
    key.setFont(font(KEY_FONT_SIZE));
    // The keyboard keys are read by typed(), so a key that took the focus
    // would change nothing; without it no key stays marked.
    key.setFocusable(false);
    key.addActionListener(event -> action.run());
    keys.add(key);
    return key;
  }

  private JLabel styledEntry() {
    entryLabel.setName(ENTRY_NAME);
    entryLabel.setFont(font(ENTRY_FONT_SIZE));
    entryLabel.setHorizontalAlignment(SwingConstants.CENTER);
    entryLabel.setBorder(BorderFactory.createTitledBorder("Destination"));
    return entryLabel;
  }

  private JLabel styledElevator() {
    elevatorLabel.setName(ELEVATOR_NAME);
    elevatorLabel.setFont(font(ELEVATOR_FONT_SIZE));
    elevatorLabel.setHorizontalAlignment(SwingConstants.CENTER);
    return elevatorLabel;
  }

  private JTextArea styledMessage() {
    messageArea.setName(MESSAGE_NAME);
    messageArea.setFont(font(MESSAGE_FONT_SIZE));
    messageArea.setEditable(false);
    messageArea.setFocusable(false);
    messageArea.setOpaque(false);
    messageArea.setLineWrap(true);
    messageArea.setWrapStyleWord(true);
    return messageArea;
  }

  private static <T extends JComponent> T centered(final T component) {
    component.setAlignmentX(Component.CENTER_ALIGNMENT);
    return component;
  }

  private static Font font(final int size) {
    return new Font(Font.SANS_SERIF, Font.BOLD, size);
  }

  private static String orEmptyLabel(final String text) {
    return text.isEmpty() ? EMPTY_LABEL : text;
  }
}
