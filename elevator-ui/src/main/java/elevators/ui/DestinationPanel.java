package elevators.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;

/**
 * The contents of the window: the instruction for the user, a field to
 * type the destination floor in, a Go button, the letter of the elevator
 * to take and a message line.
 *
 * <p>There are no buttons for the floors or the digits: the user types
 * the floor with the keyboard, and Enter in the field does what Go does.
 * The field takes at most {@link DestinationScreen#MAX_ENTRY_LENGTH}
 * characters.
 *
 * <p>This class only draws: what typing or Go does and what is shown is
 * decided by a {@link DestinationScreen}, which the panel redraws from
 * after every change. While a result is shown, the text in the field is
 * selected, so what the next user types replaces it.
 *
 * <p>An Exit button asks to close the program, as "quit" does in the
 * console. What it then does is up to the window, which asks the user to
 * confirm first. It works even while the input is off, so the program can
 * always be closed.
 *
 * <p>It holds no window, only components, which can be made without a
 * screen. So the unit tests build it in a plain container, type in its
 * field, press its buttons and read its labels, without opening anything.
 * {@link SwingUserInterface} puts it in the window.
 *
 * <p>Not thread-safe: in the window everything here runs on the Swing
 * event dispatch thread.
 */
final class DestinationPanel {

  /** Name of the label with the line at the top. */
  static final String TITLE_NAME = "title";

  /** Name of the label with the instruction, above the field. */
  static final String INSTRUCTION_NAME = "instruction";

  /** Name of the field the destination is typed in. */
  static final String ENTRY_NAME = "entry";

  /** Name of the label with the elevator letter. */
  static final String ELEVATOR_NAME = "elevator";

  /** Name of the text with the message for the user. */
  static final String MESSAGE_NAME = "message";

  /** Text of the button that asks for an elevator. */
  static final String CALL_KEY = "Go";

  /** Text of the button that asks to close the program. */
  static final String EXIT_KEY = "Exit";

  /** Keeps an empty label as high as a filled one. */
  static final String EMPTY_LABEL = " ";

  private static final int GAP = 12;

  private static final int TITLE_FONT_SIZE = 16;

  private static final int INSTRUCTION_FONT_SIZE = 28;

  private static final int ENTRY_FONT_SIZE = 40;

  private static final int ENTRY_COLUMNS = 5;

  private static final int CALL_FONT_SIZE = 28;

  private static final int ELEVATOR_FONT_SIZE = 120;

  private static final int MESSAGE_FONT_SIZE = 18;

  private static final int EXIT_FONT_SIZE = 14;

  private static final int MESSAGE_ROWS = 2;

  private static final int MESSAGE_COLUMNS = 24;

  private final DestinationScreen screen;

  /** Everything the panel draws; the cursor is set on it. */
  private final JPanel root = new JPanel(new BorderLayout(GAP, GAP));

  private final JLabel instructionLabel = new JLabel(EMPTY_LABEL);

  private final JTextField entryField = new JTextField(ENTRY_COLUMNS);

  private final JButton callButton = new JButton(CALL_KEY);

  private final JLabel elevatorLabel = new JLabel(EMPTY_LABEL);

  private final JTextArea messageArea =
      new JTextArea(MESSAGE_ROWS, MESSAGE_COLUMNS);

  /** True while the panel itself writes the field, which is not typing. */
  private boolean redrawingEntry;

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
    center.add(centered(styledInstruction()));
    center.add(Box.createVerticalStrut(GAP));
    center.add(centered(entryRow()));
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

  /** Redraws the panel from the screen; told after every change. */
  private void refresh() {
    if (!entryField.getText().equals(screen.entry())) {
      redrawingEntry = true;
      try {
        entryField.setText(screen.entry());
      } finally {
        redrawingEntry = false;
      }
    }
    instructionLabel.setText(orEmptyLabel(screen.instruction()));
    elevatorLabel.setText(orEmptyLabel(screen.elevator()));
    messageArea.setText(screen.message());
    final boolean enabled = screen.isInputEnabled();
    entryField.setEnabled(enabled);
    callButton.setEnabled(enabled);
    if (enabled) {
      // Turning the field off took its focus; the user types on at once.
      entryField.requestFocusInWindow();
    }
    if (screen.isShowingResult()) {
      entryField.selectAll();
    }
    root.setCursor(enabled
        ? Cursor.getDefaultCursor()
        : Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
  }

  /** The field to type the destination in, with Go beside it. */
  private JPanel entryRow() {
    entryField.setName(ENTRY_NAME);
    entryField.setFont(font(ENTRY_FONT_SIZE));
    entryField.setHorizontalAlignment(SwingConstants.CENTER);
    entryField.setBorder(BorderFactory.createTitledBorder(
        "Destination floor"));
    ((AbstractDocument) entryField.getDocument()).setDocumentFilter(
        new LengthFilter(DestinationScreen.MAX_ENTRY_LENGTH));
    entryField.getDocument().addDocumentListener(new DocumentListener() {
      @Override
      public void insertUpdate(final DocumentEvent event) {
        typed();
      }

      @Override
      public void removeUpdate(final DocumentEvent event) {
        typed();
      }

      @Override
      public void changedUpdate(final DocumentEvent event) {
        typed();
      }
    });
    // Enter in the field.
    entryField.addActionListener(event -> screen.submit());

    callButton.setFont(font(CALL_FONT_SIZE));
    // The typing goes to the field; Go never takes the focus from it.
    callButton.setFocusable(false);
    callButton.addActionListener(event -> screen.submit());

    final JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, GAP, 0));
    row.add(entryField);
    row.add(callButton);
    return row;
  }

  /** Passes what the user typed in the field to the screen. */
  private void typed() {
    if (!redrawingEntry) {
      screen.type(entryField.getText());
    }
  }

  /**
   * Builds the Exit button, at the bottom right. It is never turned off.
   */
  private JPanel exitBar(final Runnable onExit) {
    final JButton exit = new JButton(EXIT_KEY);
    exit.setFont(font(EXIT_FONT_SIZE));
    exit.setFocusable(false);
    exit.addActionListener(event -> {
      onExit.run();
      // After No in the question the next user types on at once.
      entryField.requestFocusInWindow();
    });
    final JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
    bar.add(exit);
    return bar;
  }

  private JLabel styledInstruction() {
    instructionLabel.setName(INSTRUCTION_NAME);
    instructionLabel.setFont(font(INSTRUCTION_FONT_SIZE));
    instructionLabel.setHorizontalAlignment(SwingConstants.CENTER);
    return instructionLabel;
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

  /** Refuses a change that would make the text longer than a limit. */
  private static final class LengthFilter extends DocumentFilter {

    private final int maxLength;

    LengthFilter(final int limit) {
      this.maxLength = limit;
    }

    @Override
    public void insertString(final FilterBypass bypass, final int offset,
                             final String text, final AttributeSet attributes)
        throws BadLocationException {
      replace(bypass, offset, 0, text, attributes);
    }

    @Override
    public void replace(final FilterBypass bypass, final int offset,
                        final int length, final String text,
                        final AttributeSet attributes)
        throws BadLocationException {
      final int added = text == null ? 0 : text.length();
      if (bypass.getDocument().getLength() - length + added <= maxLength) {
        super.replace(bypass, offset, length, text, attributes);
      }
    }
  }
}
