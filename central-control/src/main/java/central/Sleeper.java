package central;

// Η αναμονή ανάμεσα στις επαναλήψεις, πίσω από ένα interface ώστε τα tests
// να την καταγράφουν χωρίς να περιμένουν πραγματικά.
@FunctionalInterface
interface Sleeper {

    void sleep(long milliseconds) throws InterruptedException;
}
