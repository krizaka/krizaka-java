package com.krizaka.canary.compatibility;

/** The release before: it still has {@code farewell}. */
public final class Greeting {

  private Greeting() {}

  /** The greeting. */
  public static String hello(String name) {
    return "Hello " + name;
  }

  /** Removed since. */
  public static String farewell(String name) {
    return "Farewell " + name;
  }
}
