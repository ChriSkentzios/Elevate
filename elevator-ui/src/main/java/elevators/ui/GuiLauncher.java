package elevators.ui;

import java.awt.HeadlessException;

/**
 * Opens the window of the graphical interface. {@link Main} opens it
 * through this interface instead of creating the window itself, so that
 * the unit tests can check what --gui opens without a screen.
 */
@FunctionalInterface
public interface GuiLauncher {

  /**
   * Opens the window and returns at once; the window then lives on the
   * Swing event dispatch thread until it is closed.
   *
   * @param floor The installation floor of the window.
   * @param building The building's floor bounds.
   * @param service The service that assigns elevators.
   * @throws HeadlessException If there is no screen to show it on.
   */
  void open(int floor, BuildingConfiguration building,
            AssignmentService service);
}
