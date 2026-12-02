package com.sbertech.core.dto;

import com.sbertech.core.RoleEnum;

import java.util.Set;

public record AdminUserDto(
        String id,
        String username,
        String email,
        String firstName,
        String lastName,
        Set<RoleEnum> roles,
        boolean blocked
) {}
