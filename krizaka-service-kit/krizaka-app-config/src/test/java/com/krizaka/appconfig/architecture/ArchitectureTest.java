package com.krizaka.appconfig.architecture;

import com.krizaka.test.architecture.StandardArchitectureTest;

class ArchitectureTest extends StandardArchitectureTest {

  ArchitectureTest() {
    super(
        "com.krizaka.appconfig",
        "MAX_TOP_LEVEL_CLASSES_PER_PACKAGE",
        "krizaka-internal#3253",
        "EVERY_PACKAGE_NULL_MARKED",
        "krizaka-internal#3253");
  }
}
