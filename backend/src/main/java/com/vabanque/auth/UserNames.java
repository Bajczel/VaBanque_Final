package com.vabanque.auth;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Usernames of the owners shown next to boards and categories (everyone sees whose they are). */
@Component
@Transactional(readOnly = true)
public class UserNames {

    private final AppUserRepository users;

    public UserNames(AppUserRepository users) {
        this.users = users;
    }

    /** id → username; ids without an account (null owner) are left out. */
    public Map<UUID, String> of(Collection<UUID> ids) {
        Map<UUID, String> names = new HashMap<>();
        users.findAllById(ids.stream().filter(Objects::nonNull).distinct().toList())
                .forEach(user -> names.put(user.getId(), user.getUsername()));
        return names;
    }

    public String of(UUID id) {
        return id == null ? null : users.findById(id).map(AppUser::getUsername).orElse(null);
    }
}
