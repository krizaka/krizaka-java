package com.krizaka.test.architecture.fixture.layers.good.application.service;

import com.krizaka.test.architecture.fixture.layers.good.domain.model.Order;
import com.krizaka.test.architecture.fixture.layers.good.domain.ports.OrderStore;

public record OrderService(OrderStore store) {
  public Order read(String id) {
    return store.find(id);
  }
}
