package gr.aueb.dmst.mainelevators;
import java.util.LinkedList;
import java.util.Queue;

public class WaitingQueue {

    private static final int CAPACITY = 50; //χωρητικότητα ουράς αιτημάτων

    private static final Queue<Request> waitingqueue = new LinkedList<>(); //δημιουργία oυράς αιτημάτων

    public static class Request {

        private final int startfloor;
        private final int destfloor;

        public Request(int startfloor, int destfloor) { //κατασκευααστής αιτημάτων χρηστών
            this.startfloor = startfloor;
            this.destfloor = destfloor;
        }

        public int getStartfloor() { // επιστροφή ορόφου παραλαβής επιβάτη όταν ελευθερωθεί ανελκυστήρας
            return startfloor;
        }

        public int getDestfloor(){ // επιστροφή ορόφου προορισμού χήστη όταν ελευθερωθεί ανελκυστήρας
            return destfloor;
        }
    }

    public static synchronized boolean addRequest(int startfloor, int destfloor) { //προσθήκη αιτήματος στην ουρά εφόσον δεν είναι γεμάτη
        if (waitingqueue.size() >= CAPACITY) {
            return false;
        } else {
            waitingqueue.add(new Request(startfloor, destfloor));
            return true;
        }
    }

    public static synchronized Request firstRequest() { // επιστρέφει το 1ο αίτημα 
       return waitingqueue.peek();
    }    

    public static synchronized void removeRequest() { // αφαιρεί το 1ο στοιχείο της ουράς
        waitingqueue.poll();
    }

    public static synchronized boolean EmptyQueue() {
       return waitingqueue.isEmpty();
    }
}
