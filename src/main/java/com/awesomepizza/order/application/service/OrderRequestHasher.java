package com.awesomepizza.order.application.service;

import com.awesomepizza.order.domain.model.OrderItem;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

final class OrderRequestHasher {

    private static final HexFormat HEX = HexFormat.of();

    private OrderRequestHasher() {
    }

    static String hash(String customerName, String notes, List<OrderItem> items) {
        StringBuilder canonical = new StringBuilder();
        appendField(canonical, customerName);
        appendField(canonical, notes);
        canonical.append(items.size()).append('|');
        for (OrderItem item : items) {
            appendField(canonical, item.pizzaName());
            canonical.append(item.quantity()).append('|');
            appendField(canonical, item.notes());
        }

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HEX.formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", ex);
        }
    }

    private static void appendField(StringBuilder builder, String value) {
        if (value == null) {
            builder.append("\0|");
        } else {
            builder.append(value.length()).append(':').append(value).append('|');
        }
    }
}
