package com.krizaka.billing.architecture;

import com.krizaka.test.architecture.Layers;
import com.krizaka.test.architecture.Layers.Layer;
import com.krizaka.test.architecture.StandardArchitectureTest;

/** The Krizaka standard for {@code krizaka-billing-api}; its siblings share the base package. */
class ArchitectureTest extends StandardArchitectureTest {

  ArchitectureTest() {
    super(
        "com.krizaka.billing",
        "MAX_TOP_LEVEL_CLASSES_PER_PACKAGE",
        "krizaka-internal#3271",
        "EVERY_PACKAGE_NULL_MARKED",
        "krizaka-internal#3271");
  }

  @Override
  protected String artifact() {
    return "krizaka-billing-api";
  }

  @Override
  protected Layers layers() {
    return Layers.usual()
        .without(
            "the contract only: the service holds the rest",
            Layer.APPLICATION,
            Layer.ADAPTERS,
            Layer.PERSISTENCE,
            Layer.ENTRY);
  }
}
