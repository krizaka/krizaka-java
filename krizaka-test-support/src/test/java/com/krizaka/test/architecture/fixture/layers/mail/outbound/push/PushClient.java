package com.krizaka.test.architecture.fixture.layers.mail.outbound.push;

import com.krizaka.test.architecture.fixture.layers.mail.mail.infrastructure.adapter.mail.wire.Envelope;

public record PushClient(Envelope text) {}
