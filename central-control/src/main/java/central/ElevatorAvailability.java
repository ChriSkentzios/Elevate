public class ElevatorAvailability {

    public static int[] people = new int[2];
    public static boolean[] available = new boolean[2];

    static {
        for (int i = 0; i < 2; i++) {
            people[i] = 0;
            available[i] = true;
        }
    }
    
    public static synchronized boolean getAvailability(int elevator) {
        return available[elevator];
    }

    public static synchronized void newEntrance(int elevator) {
        
        if (elevator < 0 || elevator >= 2) {
            throw new IllegalArgumentException("Invalid elevator index");
        }

        if (people[elevator] < 12) {
            people[elevator]++;
        }

        if (people[elevator] < 12){
            available[elevator] = true;
        }else{
            available[elevator] = false;
        }
    }

    public static void exitElevator(int elevator) {
    if (elevator < 0 || elevator >= 2) {
        throw new IllegalArgumentException("Invalid elevator index");
    }

    if (people[elevator] > 0) {
        people[elevator]--;
    }

    available[elevator] = true;
    }

}
