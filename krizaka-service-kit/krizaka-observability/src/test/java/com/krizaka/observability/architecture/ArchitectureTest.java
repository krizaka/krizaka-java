package com.krizaka.observability.architecture;

import com.krizaka.test.architecture.Layers;
import com.krizaka.test.architecture.StandardArchitectureTest;

class ArchitectureTest extends StandardArchitectureTest {

  ArchitectureTest() {
    super("com.krizaka.observability", "EVERY_PACKAGE_NULL_MARKED", "krizaka-internal#3257");
  }

  @Override
  protected Layers layers() {
    return Layers.none("a technical library");
  }
}
