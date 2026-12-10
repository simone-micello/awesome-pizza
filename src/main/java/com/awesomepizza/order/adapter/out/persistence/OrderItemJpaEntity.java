package com.awesomepizza.order.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "order_items")
public class OrderItemJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private OrderJpaEntity order;

    @Column(name = "pizza_name", nullable = false, length = 100)
    private String pizzaName;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "notes", length = 255)
    private String notes;

    protected OrderItemJpaEntity() {
    }

    public OrderItemJpaEntity(String pizzaName, int quantity, String notes) {
        this.pizzaName = pizzaName;
        this.quantity = quantity;
        this.notes = notes;
    }

    public Long getId() {
        return id;
    }

    public OrderJpaEntity getOrder() {
        return order;
    }

    void setOrder(OrderJpaEntity order) {
        this.order = order;
    }

    public String getPizzaName() {
        return pizzaName;
    }

    public int getQuantity() {
        return quantity;
    }

    public String getNotes() {
        return notes;
    }
}
