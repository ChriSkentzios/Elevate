package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.event.KeyEvent;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.text.JTextComponent;
import org.junit.jupiter.api.Test;

/**
 * Builds the contents of the window in a plain container, without a
 * window or a screen (the tests run with java.awt.headless), presses its
 * buttons and types keys, and reads what its labels show.
 *
 * <p>As in {@link DestinationScreenTest}, the calls to the service wait
 * in a {@link ManualBackgroundCaller} and time moves only on a
 * {@link ManualScheduler}. The buttons are pressed with
 * {@code doClick(0)}, which does not hold them down for any time.
 */
class DestinationPanelTest {

  private static final String PROMPT = "Enter your destination floor.";

  private static final String WAIT =
      "No elevator is free right now. Please wait...";

  private static final String NOT_RESPONDING =
      "The elevator system is not responding. Please try again.";

  private static final String EMPTY = " ";

  private static final List<String> KEY_LABELS = List.of(
      "1", "2", "3", "4", "5", "6", "7", "8", "9", "Del", "0", "Go");

  /** Floors 0 to 2. */
  private final BuildingConfiguration building =
      new BuildingConfiguration(0, 3);

  private final ManualBackgroundCaller caller = new ManualBackgroundCaller();

  private final ManualScheduler scheduler = new ManualScheduler();

  /** Stands in for the window's content pane. */
  private final JPanel container = new JPanel();

  /** How many times the Exit button asked to close the program. */
  private int exitRequests;

  /**
   * Builds the panel into the container of the test.
   *
   * @param buildingConfig The floor bounds.
   * @param service The service that assigns elevators.
   * @return The panel.
   */
  private DestinationPanel panel(final BuildingConfiguration buildingConfig,
                                 final AssignmentService service) {
    return new DestinationPanel(container, 0, buildingConfig, service,
        caller, scheduler, () -> exitRequests++);
  }

  /** A panel at floor 0 of floors 0 to 2, assigning at once. */
  private DestinationPanel panel() {
    return panel(building, new MockAssignmentService(2));
  }

  /** Every component under the container that matches. */
  private List<Component> find(final Predicate<Component> wanted) {
    final List<Component> found = new ArrayList<>();
    collect(container, wanted, found);
    return found;
  }

  private static void collect(final Container parent,
                              final Predicate<Component> wanted,
                              final List<Component> found) {
    for (final Component child : parent.getComponents()) {
      if (wanted.test(child)) {
        found.add(child);
      }
      if (child instanceof Container inner) {
        collect(inner, wanted, found);
      }
    }
  }

  /** The text of the label or text area with the given name. */
  private String text(final String name) {
    final Component component =
        find(c -> name.equals(c.getName())).get(0);
    if (component instanceof JLabel label) {
      return label.getText();
    }
    return ((JTextComponent) component).getText();
  }

  private List<JButton> buttons() {
    final List<JButton> buttons = new ArrayList<>();
    for (final Component component : find(c -> c instanceof JButton)) {
      buttons.add((JButton) component);
    }
    return buttons;
  }

  /** The keys of the keypad: every button but Exit. */
  private List<JButton> keypadButtons() {
    final List<JButton> keys = new ArrayList<>();
    for (final JButton button : buttons()) {
      if (!DestinationPanel.EXIT_KEY.equals(button.getText())) {
        keys.add(button);
      }
    }
    return keys;
  }

  private JButton button(final String label) {
    for (final JButton button : buttons()) {
      if (label.equals(button.getText())) {
        return button;
      }
    }
    throw new AssertionError("No key \"" + label + "\".");
  }

  /** Clicks the given keys one by one. */
  private void click(final String... labels) {
    for (final String label : labels) {
      button(label).doClick(0);
    }
  }

  /** The cursor shown over the panel. */
  private int cursorType() {
    return container.getComponent(0).getCursor().getType();
  }

  private KeyEvent typedKey(final char key) {
    return new KeyEvent(container, KeyEvent.KEY_TYPED, 0L, 0,
        KeyEvent.VK_UNDEFINED, key);
  }

  @Test
  void panelIsAddedToTheGivenContainer() {
    panel();
    assertEquals(1, container.getComponentCount());
  }

  @Test
  void titleShowsInstallationFloorAndFloorRange() {
    panel();
    assertEquals("Elevator interface - floor 0 (floors 0 to 2).",
        text(DestinationPanel.TITLE_NAME));
  }

  @Test
  void newPanelShowsPromptAndEmptyLabels() {
    panel();
    assertEquals(PROMPT, text(DestinationPanel.MESSAGE_NAME));
    assertEquals(EMPTY, text(DestinationPanel.ENTRY_NAME));
    assertEquals(EMPTY, text(DestinationPanel.ELEVATOR_NAME));
    assertEquals(Cursor.DEFAULT_CURSOR, cursorType());
  }

  @Test
  void keypadHasTheTenDigitsDeleteAndGo() {
    panel();
    final List<String> labels = new ArrayList<>();
    for (final JButton button : keypadButtons()) {
      labels.add(button.getText());
    }
    assertEquals(KEY_LABELS, labels);
  }

  @Test
  void clickedDigitsAreShownAsTheDestination() {
    panel(new BuildingConfiguration(0, 200), new MockAssignmentService(2));
    click("1", "2", "5");
    assertEquals("125", text(DestinationPanel.ENTRY_NAME));
  }

  @Test
  void clickingDeleteRemovesTheLastDigit() {
    panel(new BuildingConfiguration(0, 200), new MockAssignmentService(2));
    click("1", "2", "Del");
    assertEquals("1", text(DestinationPanel.ENTRY_NAME));
  }

  @Test
  void clickingGoShowsAssignedElevatorLetterAndMessage() {
    panel();
    click("2", "Go");
    caller.runNext();
    assertEquals("A", text(DestinationPanel.ELEVATOR_NAME));
    assertEquals("Take elevator A.", text(DestinationPanel.MESSAGE_NAME));
  }

  @Test
  void keysAreOffWithWaitCursorWhileRequestIsInProgress() {
    panel();
    click("2", "Go");
    for (final JButton button : keypadButtons()) {
      assertFalse(button.isEnabled(), button.getText());
    }
    assertEquals(Cursor.WAIT_CURSOR, cursorType());
  }

  @Test
  void clickingKeyThatIsOffDoesNothing() {
    panel();
    click("2", "Go", "1", "Go");
    assertEquals("2", text(DestinationPanel.ENTRY_NAME));
    assertEquals(1, caller.pendingCount());
  }

  @Test
  void keysAreOnWithDefaultCursorOnceTheAnswerArrives() {
    panel();
    click("2", "Go");
    caller.runNext();
    for (final JButton button : keypadButtons()) {
      assertTrue(button.isEnabled(), button.getText());
    }
    assertEquals(Cursor.DEFAULT_CURSOR, cursorType());
  }

  @Test
  void waitMessageIsShownWithKeysOffWhileTheRequestWaits() {
    panel(building, new MockAssignmentService(2, 3));
    click("2", "Go");
    caller.runNext();
    assertEquals(WAIT, text(DestinationPanel.MESSAGE_NAME));
    assertEquals(EMPTY, text(DestinationPanel.ELEVATOR_NAME));
    assertFalse(button("Go").isEnabled());
  }

  @Test
  void notRespondingIsShownWhenTheServiceDoesNotAnswer() {
    panel(building, new MockAssignmentService(2).failOnRequest(1));
    click("2", "Go");
    caller.runNext();
    assertEquals(NOT_RESPONDING, text(DestinationPanel.MESSAGE_NAME));
    assertTrue(button("Go").isEnabled());
  }

  @Test
  void labelsAreEmptiedWhenTheScreenClears() {
    panel();
    click("2", "Go");
    caller.runNext();
    scheduler.advance(Duration.ofSeconds(10));
    assertEquals(EMPTY, text(DestinationPanel.ELEVATOR_NAME));
    assertEquals(EMPTY, text(DestinationPanel.ENTRY_NAME));
    assertEquals(PROMPT, text(DestinationPanel.MESSAGE_NAME));
  }

  @Test
  void typedDigitAndEnterAskForAnElevator() {
    final DestinationPanel panel = panel();
    assertTrue(panel.typed(typedKey('2')));
    assertTrue(panel.typed(typedKey('\n')));
    caller.runNext();
    assertEquals("Take elevator A.", text(DestinationPanel.MESSAGE_NAME));
  }

  @Test
  void typedBackspaceRemovesTheLastDigit() {
    final DestinationPanel panel =
        panel(new BuildingConfiguration(0, 200), new MockAssignmentService(2));
    panel.typed(typedKey('1'));
    panel.typed(typedKey('2'));
    assertTrue(panel.typed(typedKey('\b')));
    assertEquals("1", text(DestinationPanel.ENTRY_NAME));
  }

  @Test
  void otherTypedKeyIsLeftForTheOtherComponents() {
    final DestinationPanel panel = panel();
    assertFalse(panel.typed(typedKey('a')));
    assertEquals(EMPTY, text(DestinationPanel.ENTRY_NAME));
  }

  @Test
  void keyPressedOrReleasedEventIsNotUsed() {
    final DestinationPanel panel = panel();
    final KeyEvent pressed = new KeyEvent(container, KeyEvent.KEY_PRESSED,
        0L, 0, KeyEvent.VK_2, '2');
    assertFalse(panel.typed(pressed));
    assertEquals(EMPTY, text(DestinationPanel.ENTRY_NAME));
  }

  @Test
  void exitButtonIsShownApartFromTheKeypad() {
    panel();
    assertEquals(KEY_LABELS.size() + 1, buttons().size());
    assertTrue(button("Exit").isEnabled());
    assertEquals(0, exitRequests);
  }

  @Test
  void clickingExitAsksToCloseTheProgram() {
    panel();
    click("Exit");
    assertEquals(1, exitRequests);
  }

  @Test
  void clickingExitDoesNotChangeWhatIsShown() {
    panel();
    click("2", "Exit");
    assertEquals("2", text(DestinationPanel.ENTRY_NAME));
    assertEquals(PROMPT, text(DestinationPanel.MESSAGE_NAME));
    assertEquals(0, caller.pendingCount());
  }

  @Test
  void exitStaysOnAndWorksWhileRequestIsInProgress() {
    panel();
    click("2", "Go");
    assertTrue(button("Exit").isEnabled());
    click("Exit");
    assertEquals(1, exitRequests);
  }

  @Test
  void exitStaysOnWhileTheRequestWaits() {
    panel(building, new MockAssignmentService(2, 3));
    click("2", "Go");
    caller.runNext();
    assertEquals(WAIT, text(DestinationPanel.MESSAGE_NAME));
    assertTrue(button("Exit").isEnabled());
  }
}
