package io.github.luigiiorio.jobfinder.account;

import java.time.Instant;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The accounts of the users. The rules, with their reasons, are in docs/04-domain-model.md. */
@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final AccountRepository accounts;
    private final AccountIdentityRepository identities;
    private final FindByIndexNameSessionRepository<?> sessions;
    private final int monthsKept;

    AccountService(AccountRepository accounts, AccountIdentityRepository identities, FindByIndexNameSessionRepository<?> sessions,
                   @Value("${jobfinder.account.months-kept}") int monthsKept) {
        this.accounts = accounts;
        this.identities = identities;
        this.sessions = sessions;
        this.monthsKept = monthsKept;
    }

    /**
     * Finds the account of who has just logged in, or creates it. First by the number that Google or GitHub gives to the
     * person, which never changes, then by email: the same email on both is the same account.
     *
     * @param email verified by the provider, otherwise anybody could take the account of somebody else
     */
    @Transactional
    public LoggedInAccount login(LoginProvider provider, String subject, String email, String name, Instant now) {
        String address = email.toLowerCase(Locale.ROOT);
        Optional<Account> known = identities.findByProviderAndSubject(provider, subject).map(AccountIdentity::getAccount);
        Account account = known.or(() -> accounts.findByEmail(address))
                .orElseGet(() -> accounts.save(new Account(address, name, now)));
        if (known.isEmpty()) {
            identities.save(new AccountIdentity(account, provider, subject));
        } else if (!account.getEmail().equals(address) && accounts.findByEmail(address).isEmpty()) {
            // An old address can be given to another person one day: it must not open this account
            account.changeEmail(address);
        }
        account.changeName(name);
        account.seen(now);
        return new LoggedInAccount(account.getId(), account.getName());
    }

    /** Called on every page of a logged in user. Empty if the account was deleted: then nobody is logged in. */
    @Transactional
    public Optional<LoggedInAccount> visit(Long id, Instant now) {
        return accounts.findById(id).map(account -> {
            account.seen(now);
            return new LoggedInAccount(account.getId(), account.getName());
        });
    }

    /** The filters as JSON, empty if the user never chose them. */
    @Transactional(readOnly = true)
    public Optional<String> filters(Long id) {
        return accounts.findById(id).map(Account::getFilters);
    }

    @Transactional
    public void changeFilters(Long id, String json) {
        accounts.findById(id).ifPresent(account -> account.changeFilters(json));
    }

    @Transactional(readOnly = true)
    Optional<AccountDetails> details(Long id) {
        return accounts.findById(id).map(account -> new AccountDetails(account.getName(), account.getEmail(),
                identities.findByAccountIdOrderByProvider(id).stream()
                        .map(identity -> identity.getProvider().getLabel()).distinct().toList()));
    }

    /** Deletes the account with everything it saved, and logs it out from every device. */
    @Transactional
    public void delete(Long id) {
        accounts.deleteWithEverything(id);
        sessions.findByPrincipalName(id.toString()).keySet().forEach(sessions::deleteById);
        log.info("An account was deleted by its user");
    }

    /** Every night. With more copies of the app the second one finds nothing to delete. */
    @Scheduled(cron = "${jobfinder.account.cleanup-cron}", zone = "${jobfinder.sync.zone}")
    @Transactional
    public void deleteForgottenAccounts() {
        int deleted = deleteForgottenAccounts(Instant.now());
        if (deleted > 0) {
            log.info("{} accounts deleted: not seen for {} months", deleted, monthsKept);
        }
    }

    @Transactional
    public int deleteForgottenAccounts(Instant now) {
        return accounts.deleteNotSeenSince(now.atZone(ZoneOffset.UTC).minus(Period.ofMonths(monthsKept)).toInstant());
    }

    public int getMonthsKept() {
        return monthsKept;
    }
}
