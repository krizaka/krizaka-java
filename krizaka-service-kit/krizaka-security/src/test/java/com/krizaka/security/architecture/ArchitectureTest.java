package com.krizaka.security.architecture;

import com.krizaka.test.architecture.Layers;
import com.krizaka.test.architecture.StandardArchitectureTest;

class ArchitectureTest extends StandardArchitectureTest {

  ArchitectureTest() {
    super("com.krizaka.security", "EVERY_PACKAGE_NULL_MARKED", "krizaka-internal#3260");
  }

  @Override
  protected Layers layers() {
    return Layers.none("a technical library");
  }
}
