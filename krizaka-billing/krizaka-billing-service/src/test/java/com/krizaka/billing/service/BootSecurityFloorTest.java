package com.krizaka.billing.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootVersion;

/**
 * krizaka-internal#7952: Spring Boot 4.1.0 to 4.1.2 let a trailing slash bypass the request
 * matchers (GHSA-qrf8-rpgm-gx6r, fixed in 4.1.3). The billing module's {@code spring-boot.version}
 * may not fall back below the fix; this goes red on 4.1.2, where the trailing-slash IT still
 * passes.
 */
class BootSecurityFloorTest {

  private static final Runtime.Version FIRST_PATCHED_BOOT = Runtime.Version.parse("4.1.3");

  @Test
  void billingRunsASpringBootAtOrAboveTheTrailingSlashFix() {
    Runtime.Version running = Runtime.Version.parse(SpringBootVersion.getVersion());

    assertThat(running).isGreaterThanOrEqualTo(FIRST_PATCHED_BOOT);
  }
}
