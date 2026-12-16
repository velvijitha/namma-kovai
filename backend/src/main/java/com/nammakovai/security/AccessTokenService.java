package com.nammakovai.security;

import com.nammakovai.user.RoleName;
import com.nammakovai.user.User;
import java.time.Instant;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Creates the short-lived access token: a signed pass that says who you are and which roles you have. */
@Service
public class AccessTokenService {

    static final String ROLES_CLAIM = "roles";

    private final JwtEncoder encoder;
    private final AppSecurityProperties properties;

    public AccessTokenService(JwtEncoder encoder, AppSecurityProperties properties) {
        this.encoder = encoder;
        this.properties = properties;
    }

    public String createFor(User user) {
        Instant now = Instant.now();
        // A JWT is signed, not encrypted: anyone holding it can read it. So it
        // carries only the user's ID and roles, never the e-mail address.
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .claim(ROLES_CLAIM, user.getRoleNames().stream().map(RoleName::name).toList())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
