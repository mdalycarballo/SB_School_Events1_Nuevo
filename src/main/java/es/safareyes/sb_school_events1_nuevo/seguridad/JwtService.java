package es.safareyes.sb_school_events1_nuevo.seguridad;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

@Service
public class JwtService {
    private final JwtEncoder codificador;
    private final JwtDecoder decodificador;
    private final long minutos;
    private final String emisor;

    public JwtService(@Value("${jwt.secreto}") String secreto,
                      @Value("${jwt.minutos}") long minutos,
                      @Value("${jwt.emisor}") String emisor) {
        SecretKey clave = new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.codificador = new NimbusJwtEncoder(new ImmutableSecret<>(clave));
        this.decodificador = NimbusJwtDecoder.withSecretKey(clave)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        this.minutos = minutos;
        this.emisor = emisor;
    }
    public Jwt validar(String token) {
        return decodificador.decode(token);
    }
}

/* --- APUNTES DE CLASE ---
//generar un token con el que se calculara cuanto rato puede estar el usuario dentro de la aplicacion, mediante el rol que tenga...
public String generar(UsuarioAplicacion usuario) {
    Instant ahora = Instant.now();
    JwtClaimsSet contenido = JwtClaimsSet.builder()
            .issuer(emisor)
            .issuedAt(ahora)//momento que se ejecuta el metodo -  con la fecha?
            .expiresAt(ahora.plus(minutos, ChronoUnit.MINUTES))//cuando va ha dejar de funcionar el metdoo sumando el tiempo que hayamos puesto nosotros
            .subject(detalles.getUsername())

            //se pueden meter mas parametros simplemente anadiendo nuevos claim
            //.claim("rol",usuario.gerRol().name())...

            .claim("rol", detalles.usuario().getRol().name())
            .claim("nombre", detalles.usuario().getNombre())
            .build();
    return codificador.encode(JwtEncoderParameters.from(contenido)).getTokenValue();
}
*/