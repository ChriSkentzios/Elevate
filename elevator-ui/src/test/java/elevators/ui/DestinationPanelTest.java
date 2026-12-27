package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import org.junit.jupiter.api.Test;

/**
 * Builds the contents of the window in a plain container, without a
 * window or a screen (the tests run with java.awt.headless), types in its
 * field, presses its buttons, and reads what its labels show.
 *
 * <p>As in {@link DestinationScreenTest}, the calls to the service wait
 * in a {@link ManualBackgroundCaller} and time moves only on a
 * {@link ManualScheduler}. The buttons are pressed with
 * {@code doClick(0)}, which does not hold them down for any time.
 */
class DestinationPanelTest {

  private static final String INSTRUCTION =
      "Type your floor and press Enter";

  private static final String WAIT =
      "No elevator is free right now. Please wait...";

  private static final String NOT_RESPONDING =
      "The elevator system is not responding. Please try again.";

  private static final String EMPTY = " ";

  private static final String NOT_A_NUMBER =
      "\"abc\" is not a floor number. Please type a whole number.";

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

  /** The component with the given name. */
  private Component named(final String name) {
    return find(c -> name.equals(c.getName())).get(0);
  }

  /** Lays out a container and everything in it, as a window would. */
  private static void layOut(final Container parent) {
    parent.doLayout();
    for (final Component child : parent.getComponents()) {
      if (child instanceof Container inner) {
        layOut(inner);
      }
    }
  }

  /** The top edge of a component, measured from the container's top. */
  private int top(final Component component) {
    return SwingUtilities.convertPoint(component, 0, 0, container).y;
  }

  /** The bottom edge, measured from the container's top. */
  private int bottom(final Component component) {
    return top(component) + component.getHeight();
  }

  /** The text of the label or text area with the given name. */
  private String text(final String name) {
    final Component component = named(name);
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

  /** The field the destination is typed in. */
  private JTextField field() {
    return (JTextField) find(
        c -> DestinationPanel.ENTRY_NAME.equals(c.getName())).get(0);
  }

  /** Types the given text at the caret, as the user's keys do. */
  private void type(final String text) {
    field().replaceSelection(text);
  }

  /** Presses Enter in the field. */
  private void enter() {
    field().postActionEvent();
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
  void newPanelShowsInstructionEmptyFieldAndEmptyLabels() {
    panel();
    assertEquals(INSTRUCTION, text(DestinationPanel.INSTRUCTION_NAME));
    assertEquals("", text(DestinationPanel.MESSAGE_NAME));
    assertEquals("", text(DestinationPanel.ENTRY_NAME));
    assertEquals(EMPTY, text(DestinationPanel.ELEVATOR_NAME));
    assertTrue(field().isEnabled());
    assertTrue(field().isEditable());
    assertEquals(Cursor.DEFAULT_CURSOR, cursorType());
  }

  @Test
  void onlyButtonsAreGoAndExitWithNoFloorOrDigitButtons() {
    panel(new BuildingConfiguration(0, 200), new MockAssignmentService(2));
    final List<String> labels = new ArrayList<>();
    for (final JButton button : buttons()) {
      labels.add(button.getText());
    }
    assertEquals(List.of("Go", "Exit"), labels);
  }

  @Test
  void instructionIsAboveTheFieldAndLargerThanTheMessage() {
    panel();
    container.setSize(container.getPreferredSize());
    layOut(container);
    final Component instruction = named(DestinationPanel.INSTRUCTION_NAME);
    final Component message = named(DestinationPanel.MESSAGE_NAME);
    assertTrue(bottom(instruction) <= top(field()));
    assertTrue(bottom(field()) <= top(message));
    assertTrue(instruction.getFont().getSize()
        > message.getFont().getSize());
  }

  @Test
  void instructionIsHiddenWhileElevatorIsShown() {
    panel();
    type("2");
    click("Go");
    caller.runNext();
    assertEquals(EMPTY, text(DestinationPanel.INSTRUCTION_NAME));
  }

  @Test
  void instructionStaysAfterRefusal() {
    panel();
    type("abc");
    click("Go");
    assertEquals(INSTRUCTION, text(DestinationPanel.INSTRUCTION_NAME));
    assertEquals(NOT_A_NUMBER, text(DestinationPanel.MESSAGE_NAME));
  }

  @Test
  void typedTextIsShownInTheField() {
    panel(new BuildingConfiguration(0, 200), new MockAssignmentService(2));
    type("125");
    assertEquals("125", text(DestinationPanel.ENTRY_NAME));
  }

  @Test
  void fieldTakesAtMostNineCharacters() {
    panel();
    type("123456789");
    type("0");
    assertEquals("123456789", text(DestinationPanel.ENTRY_NAME));
  }

  @Test
  void pastedTextLongerThanTheLimitIsRefusedWhole() {
    panel();
    type("1234567890");
    assertEquals("", text(DestinationPanel.ENTRY_NAME));
  }

  @Test
  void clickingGoShowsAssignedElevatorLetterAndMessage() {
    panel();
    type("2");
    click("Go");
    caller.runNext();
    assertEquals("A", text(DestinationPanel.ELEVATOR_NAME));
    assertEquals("Take elevator A.", text(DestinationPanel.MESSAGE_NAME));
  }

  @Test
  void enterInTheFieldAsksForAnElevator() {
    panel();
    type("2");
    enter();
    caller.runNext();
    assertEquals("Take elevator A.", text(DestinationPanel.MESSAGE_NAME));
  }

  @Test
  void textThatIsNoNumberShowsTheConsoleMessage() {
    panel();
    type("abc");
    click("Go");
    assertEquals(NOT_A_NUMBER, text(DestinationPanel.MESSAGE_NAME));
    assertEquals(0, caller.pendingCount());
  }

  @Test
  void floorOutOfRangeShowsItsMessage() {
    panel();
    type("-1");
    enter();
    assertEquals("Floor -1 is out of range (0 to 2).",
        text(DestinationPanel.MESSAGE_NAME));
  }

  @Test
  void inputIsOffWithWaitCursorWhileRequestIsInProgress() {
    panel();
    type("2");
    click("Go");
    assertFalse(field().isEnabled());
    assertFalse(button("Go").isEnabled());
    assertEquals(Cursor.WAIT_CURSOR, cursorType());
  }

  @Test
  void goAndEnterThatAreOffDoNothing() {
    panel();
    type("2");
    click("Go");
    click("Go");
    enter();
    assertEquals("2", text(DestinationPanel.ENTRY_NAME));
    assertEquals(1, caller.pendingCount());
  }

  @Test
  void inputIsOnWithDefaultCursorOnceTheAnswerArrives() {
    panel();
    type("2");
    click("Go");
    caller.runNext();
    assertTrue(field().isEnabled());
    assertTrue(button("Go").isEnabled());
    assertEquals(Cursor.DEFAULT_CURSOR, cursorType());
  }

  @Test
  void destinationIsSelectedWhileTheResultIsShown() {
    panel();
    type("2");
    click("Go");
    caller.runNext();
    assertEquals("2", field().getSelectedText());
  }

  @Test
  void typingAfterResultReplacesTheDestinationAndClearsTheResult() {
    panel();
    type("2");
    click("Go");
    caller.runNext();
    type("1");
    assertEquals("1", text(DestinationPanel.ENTRY_NAME));
    assertEquals(EMPTY, text(DestinationPanel.ELEVATOR_NAME));
    assertEquals(INSTRUCTION, text(DestinationPanel.INSTRUCTION_NAME));
    assertEquals("", text(DestinationPanel.MESSAGE_NAME));
    assertEquals(0, scheduler.pendingCount());
  }

  @Test
  void waitMessageIsShownWithInputOffWhileTheRequestWaits() {
    panel(building, new MockAssignmentService(2, 3));
    type("2");
    click("Go");
    caller.runNext();
    assertEquals(WAIT, text(DestinationPanel.MESSAGE_NAME));
    assertEquals(EMPTY, text(DestinationPanel.ELEVATOR_NAME));
    assertFalse(button("Go").isEnabled());
    assertFalse(field().isEnabled());
  }

  @Test
  void notRespondingIsShownWhenTheServiceDoesNotAnswer() {
    panel(building, new MockAssignmentService(2).failOnRequest(1));
    type("2");
    click("Go");
    caller.runNext();
    assertEquals(NOT_RESPONDING, text(DestinationPanel.MESSAGE_NAME));
    assertEquals("2", text(DestinationPanel.ENTRY_NAME));
    assertTrue(button("Go").isEnabled());
  }

  @Test
  void fieldAndLabelsAreEmptiedWhenTheScreenClears() {
    panel();
    type("2");
    click("Go");
    caller.runNext();
    scheduler.advance(Duration.ofSeconds(10));
    assertEquals(EMPTY, text(DestinationPanel.ELEVATOR_NAME));
    assertEquals("", text(DestinationPanel.ENTRY_NAME));
    assertEquals(INSTRUCTION, text(DestinationPanel.INSTRUCTION_NAME));
    assertEquals("", text(DestinationPanel.MESSAGE_NAME));
    assertTrue(field().isEnabled());
  }

  @Test
  void exitButtonIsThereAndOn() {
    panel();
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
    type("2");
    click("Exit");
    assertEquals("2", text(DestinationPanel.ENTRY_NAME));
    assertEquals(INSTRUCTION, text(DestinationPanel.INSTRUCTION_NAME));
    assertEquals("", text(DestinationPanel.MESSAGE_NAME));
    assertEquals(0, caller.pendingCount());
  }

  @Test
  void exitStaysOnAndWorksWhileRequestIsInProgress() {
    panel();
    type("2");
    click("Go");
    assertTrue(button("Exit").isEnabled());
    click("Exit");
    assertEquals(1, exitRequests);
  }

  @Test
  void exitStaysOnWhileTheRequestWaits() {
    panel(building, new MockAssignmentService(2, 3));
    type("2");
    click("Go");
    caller.runNext();
    assertEquals(WAIT, text(DestinationPanel.MESSAGE_NAME));
    assertTrue(button("Exit").isEnabled());
  }
}
