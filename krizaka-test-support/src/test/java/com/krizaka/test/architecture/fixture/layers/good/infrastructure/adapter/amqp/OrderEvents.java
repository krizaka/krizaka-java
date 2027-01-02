package com.krizaka.test.architecture.fixture.layers.good.infrastructure.adapter.amqp;

import com.krizaka.test.architecture.fixture.layers.good.infrastructure.adapter.mail.Mailer;

public record OrderEvents(Mailer mailer) {}
