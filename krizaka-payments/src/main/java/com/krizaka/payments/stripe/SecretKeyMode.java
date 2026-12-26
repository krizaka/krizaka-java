package com.krizaka.payments.stripe;

/** The mode a processor's secret key is in. */
public enum SecretKeyMode {
  TEST,
  LIVE;

  /**
   * Reads the mode of a key: test mode is recognised by its prefix, everything else is live.
   *
   * @param secretKey the API key
   * @return {@link #TEST} for a key that starts with {@code sk_test_} or {@code rk_test_}, else
   *     {@link #LIVE}
   */
  public static SecretKeyMode of(String secretKey) {
    boolean test = secretKey.startsWith("sk_test_") || secretKey.startsWith("rk_test_");
    return test ? TEST : LIVE;
  }
}
