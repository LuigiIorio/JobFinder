package io.github.luigiiorio.jobfinder.account;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One way to log in to an account: who the user is for Google, or for GitHub. */
@Entity
@Table(name = "account_identity")
class AccountIdentity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id")
    private Account account;

    @Enumerated(EnumType.STRING)
    private LoginProvider provider;
    private String subject;

    protected AccountIdentity() {
        // for JPA
    }

    AccountIdentity(Account account, LoginProvider provider, String subject) {
        this.account = account;
        this.provider = provider;
        this.subject = subject;
    }

    Account getAccount() {
        return account;
    }

    LoginProvider getProvider() {
        return provider;
    }
}
