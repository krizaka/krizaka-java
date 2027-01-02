package com.krizaka.test.architecture.fixture.layers.good.infrastructure.adapter.persistence;

import com.krizaka.test.architecture.fixture.layers.good.domain.model.Order;
import com.krizaka.test.architecture.fixture.layers.good.domain.ports.OrderStore;
import javax.sql.DataSource;

public record JdbcOrderStore(DataSource source) implements OrderStore {
  @Override
  public Order find(String id) {
    return new Order(id);
  }
}
