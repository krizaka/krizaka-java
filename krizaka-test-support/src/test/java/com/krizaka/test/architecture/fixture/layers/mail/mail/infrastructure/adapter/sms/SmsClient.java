package com.krizaka.test.architecture.fixture.layers.mail.mail.infrastructure.adapter.sms;

import com.krizaka.test.architecture.fixture.layers.mail.mail.Address;
import com.krizaka.test.architecture.fixture.layers.mail.mail.infrastructure.adapter.mail.MailClient;

public record SmsClient(Address to, MailClient client) {}
