package com.example.busbooking.repository;

import com.example.busbooking.enums.RoleName;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public class RoleManagementRepository {
    private final JdbcTemplate jdbc;

    public RoleManagementRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Account> lockAccount(Long id) {
        return jdbc.query("""
                SELECT u.status, u.email_verified, r.name
                FROM users u JOIN roles r ON r.id = u.role_id
                WHERE u.id = ? FOR UPDATE OF u
                """, (row, index) -> new Account("ACTIVE".equals(row.getString("status")),
                row.getBoolean("email_verified"), RoleName.valueOf(row.getString("name"))), id)
                .stream().findFirst();
    }

    public int updateRole(Long userId, RoleName role) {
        return jdbc.update("""
                UPDATE users SET role_id = r.id FROM roles r
                WHERE users.id = ? AND r.name = ?
                """, userId, role.name());
    }

    public record Account(boolean active, boolean verified, RoleName role) {}
}
