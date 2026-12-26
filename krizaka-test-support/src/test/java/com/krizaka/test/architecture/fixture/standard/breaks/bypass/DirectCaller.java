package com.krizaka.test.architecture.fixture.standard.breaks.bypass;

import java.net.http.HttpClient;

/** Goes round the facade that the test resources declare over this client. */
public class DirectCaller {

  private final HttpClient client = HttpClient.newHttpClient();

  public HttpClient client() {
    return client;
  }
}
