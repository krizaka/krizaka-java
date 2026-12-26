package com.krizaka.idempotency.architecture;

import com.krizaka.test.architecture.StandardArchitectureTest;

class ArchitectureTest extends StandardArchitectureTest {

  ArchitectureTest() {
    super(
        "com.krizaka.idempotency",
        "MAX_TOP_LEVEL_CLASSES_PER_PACKAGE",
        "krizaka-internal#3254",
        "EVERY_PACKAGE_NULL_MARKED",
        "krizaka-internal#3254");
  }
}
