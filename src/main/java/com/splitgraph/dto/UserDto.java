package com.splitgraph.dto;

import com.splitgraph.model.User;

public record UserDto(
        Long id,
        String name,
        String email,
        String upiId
) {
    public static UserDto from(User user) {
        return new UserDto(user.getId(), user.getName(), user.getEmail(), user.getUpiId());
    }
}
