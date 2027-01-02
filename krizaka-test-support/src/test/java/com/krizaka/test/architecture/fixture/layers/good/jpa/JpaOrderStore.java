package com.krizaka.test.architecture.fixture.layers.good.jpa;

import com.krizaka.test.architecture.fixture.layers.good.infrastructure.adapter.persistence.row.OrderRow;

public record JpaOrderStore(OrderRow last) {}
