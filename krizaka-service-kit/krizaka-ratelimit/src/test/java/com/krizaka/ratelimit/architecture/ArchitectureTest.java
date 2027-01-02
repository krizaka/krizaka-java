package com.krizaka.ratelimit.architecture;

import com.krizaka.test.architecture.Layers;
import com.krizaka.test.architecture.StandardArchitectureTest;

class ArchitectureTest extends StandardArchitectureTest {

  ArchitectureTest() {
    super(
        "com.krizaka.ratelimit",
        "FIELDS_PRIVATE",
        "krizaka-internal#3259",
        "MAX_TOP_LEVEL_CLASSES_PER_PACKAGE",
        "krizaka-internal#3259",
        "EVERY_PACKAGE_NULL_MARKED",
        "krizaka-internal#3259");
  }

  @Override
  protected Layers layers() {
    return Layers.none("a technical library");
  }
}
