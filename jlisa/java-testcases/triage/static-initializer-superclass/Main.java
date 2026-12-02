class Counter {
  static int n = 0;
}

class B {
  static int y = 1;

  static {
    Counter.n++;
  }
}

class E extends B {
  static int v = 3;
}

public class Main {
  public static void main(String[] args) {
    int read = Counter.n;
    // initializes B (through E) once
    int u = E.v;
    assert Counter.n == read + 1;
    // B is already initialized
    int a = B.y;
    assert Counter.n == read + 1;
  }
}
