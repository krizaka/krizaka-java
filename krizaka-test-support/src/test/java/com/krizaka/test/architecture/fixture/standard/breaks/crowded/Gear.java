package com.krizaka.test.architecture.fixture.standard.breaks.crowded;

/** One of eight; it uses the first one by name. */
public class Gear {

  private final Bolt bolt = new Bolt();

  public Bolt bolt() {
    return bolt;
  }
}
