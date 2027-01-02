package com.krizaka.notifications.architecture;

import com.krizaka.test.architecture.Layers;
import com.krizaka.test.architecture.Layers.Layer;
import com.krizaka.test.architecture.StandardArchitectureTest;

class ArchitectureTest extends StandardArchitectureTest {

  ArchitectureTest() {
    super("com.krizaka.notifications", "EVERY_PACKAGE_NULL_MARKED", "krizaka-internal#3256");
  }

  @Override
  protected String artifact() {
    return "krizaka-notifications-api";
  }

  @Override
  protected Layers layers() {
    return Layers.usual()
        .without(
            "the records only: the service holds the rest",
            Layer.APPLICATION,
            Layer.PORTS,
            Layer.ADAPTERS,
            Layer.PERSISTENCE,
            Layer.ENTRY);
  }
}
