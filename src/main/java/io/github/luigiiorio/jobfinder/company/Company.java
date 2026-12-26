package io.github.luigiiorio.jobfinder.company;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** A company whose job board we check. The list is inserted by Flyway migrations. */
@Entity
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Enumerated(EnumType.STRING)
    private AtsType atsType;

    private String boardSlug;

    protected Company() {
        // for JPA
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public AtsType getAtsType() {
        return atsType;
    }

    public String getBoardSlug() {
        return boardSlug;
    }
}
