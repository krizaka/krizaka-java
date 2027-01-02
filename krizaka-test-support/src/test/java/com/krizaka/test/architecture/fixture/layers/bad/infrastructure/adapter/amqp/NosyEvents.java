package com.krizaka.test.architecture.fixture.layers.bad.infrastructure.adapter.amqp;

import com.krizaka.test.architecture.fixture.layers.bad.infrastructure.adapter.mail.wire.BadLetter;

public record NosyEvents(BadLetter letter) {}
