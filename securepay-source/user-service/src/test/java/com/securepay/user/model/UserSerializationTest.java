package com.securepay.user.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UserSerializationTest {
    @Test
    void passwordHashIsNeverSerialized() throws Exception {
        User user = new User("Test User", "test@example.com", "+91 9000000000");
        user.setPasswordHash("sensitive-bcrypt-hash");
        user.setRole("CUSTOMER");

        String json = new ObjectMapper().writeValueAsString(user);

        assertFalse(json.contains("passwordHash"));
        assertFalse(json.contains("password_hash"));
        assertFalse(json.contains("sensitive-bcrypt-hash"));
        assertTrue(json.contains("test@example.com"));
        assertTrue(json.contains("CUSTOMER"));
    }
}
