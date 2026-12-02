import org.sosy_lab.sv_benchmarks.Verifier;

class Main {
  static int length(String s) {
    return s.length();
  }

  // every execution raises a runtime exception, but at different statements
  public static void main(String[] args) {
    if (Verifier.nondetBoolean())
      length(null);
    else {
      int[] a = new int[0];
      a[0] = 1;
    }
  }
}
