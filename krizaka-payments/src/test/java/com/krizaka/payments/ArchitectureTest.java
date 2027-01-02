package com.krizaka.payments;

import com.krizaka.test.architecture.Layers;
import com.krizaka.test.architecture.StandardArchitectureTest;

/**
 * The Krizaka standard, the package size frozen; the Stripe boundary is {@link StripeBoundaryTest}.
 */
class ArchitectureTest extends StandardArchitectureTest {

  ArchitectureTest() {
    super("com.krizaka.payments", "MAX_TOP_LEVEL_CLASSES_PER_PACKAGE", "krizaka-internal#8258");
  }

  @Override
  protected Layers layers() {
    return Layers.none("one port and its payment provider, no business of its own");
  }
}
