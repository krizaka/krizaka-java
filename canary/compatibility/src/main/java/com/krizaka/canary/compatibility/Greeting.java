package com.krizaka.canary.compatibility;

/** What is left of the library: {@code farewell} was in the release before. */
public final class Greeting {

  private Greeting() {}

  /** The greeting. */
  public static String hello(String name) {
    return "Hello " + name;
  }
}
