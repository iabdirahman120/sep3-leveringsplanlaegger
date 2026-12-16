package dk.via.sep3.delivery;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;

@SpringBootApplication
public class DomainApplication {

    public static void main(String[] args) {
        SpringApplication.run(DomainApplication.class, args);
    }

    /** BCrypt: langsom med vilje og med salt, så en lækket hash er dyr at knække. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Uret som en bean, så testene kan spole tiden frem og afprøve udløbne sessioner. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
