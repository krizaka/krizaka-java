package com.krizaka.test.architecture.fixture.layers.bad.domain.ports;

import com.krizaka.test.architecture.fixture.layers.bad.infrastructure.adapter.mail.wire.BadLetter;

public interface LeakingPort {
  BadLetter letter();
}
