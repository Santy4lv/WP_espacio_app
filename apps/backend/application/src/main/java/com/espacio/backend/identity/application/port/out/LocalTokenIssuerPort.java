package com.espacio.backend.identity.application.port.out;

import com.espacio.backend.identity.domain.UserAccount;
import java.time.Instant;

public interface LocalTokenIssuerPort {

    record IssuedToken(String accessToken, Instant expiresAt) {}

    IssuedToken issueToken(UserAccount account);
}
