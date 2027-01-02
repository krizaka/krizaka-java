package com.krizaka.persistence.architecture;

import com.krizaka.test.architecture.Layers;
import com.krizaka.test.architecture.StandardArchitectureTest;

class ArchitectureTest extends StandardArchitectureTest {

  ArchitectureTest() {
    super("com.krizaka.persistence", "EVERY_PACKAGE_NULL_MARKED", "krizaka-internal#3258");
  }

  @Override
  protected Layers layers() {
    return Layers.none("a technical library");
  }
}
