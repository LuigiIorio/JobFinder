package io.github.luigiiorio.jobfinder.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import io.github.luigiiorio.jobfinder.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AccountServiceTest {

    private static final Instant FIRST_DAY = Instant.parse("2027-01-10T10:00:00Z");

    @Autowired
    AccountService service;
    @Autowired
    AccountRepository repository;

    @BeforeEach
    void noAccounts() {
        repository.deleteAllInBatch();
    }

    @Test
    void anAccountIsDeleted24MonthsAfterTheLastVisitNotAfterTheLogin() {
        Long gone = login("1", "gone@example.com");
        Long back = login("2", "back@example.com");
        service.visit(back, Instant.parse("2027-02-10T10:00:00Z")); // the same login, one month later

        assertThat(service.deleteForgottenAccounts(Instant.parse("2029-01-10T09:00:00Z"))).isZero();
        assertThat(service.deleteForgottenAccounts(Instant.parse("2029-01-10T11:00:00Z"))).isEqualTo(1);
        assertThat(repository.findAll()).extracting(Account::getId).containsExactly(back).doesNotContain(gone);
    }

    @Test
    void theDayOfTheVisitIsWrittenOnceADay() {
        Long id = login("1", "anna@example.com");
        service.visit(id, FIRST_DAY.plusSeconds(3600));
        assertThat(repository.findById(id).orElseThrow().getLastSeenAt()).isEqualTo(FIRST_DAY);
    }

    @Test
    void theNumberWinsOverTheEmail() {
        Long anna = login("1", "anna@example.com");
        assertThat(login("1", "anna@new.example.com")).isEqualTo(anna);
        // Her old address now belongs to somebody else: it does not open her account
        assertThat(login("2", "anna@example.com")).isNotEqualTo(anna);
        // And she cannot take the address of another account
        assertThat(login("1", "anna@example.com")).isEqualTo(anna);
        assertThat(repository.findById(anna).orElseThrow().getEmail()).isEqualTo("anna@new.example.com");
    }

    private Long login(String subject, String email) {
        return service.login(LoginProvider.GOOGLE, subject, email, "Anna", FIRST_DAY).id();
    }
}
