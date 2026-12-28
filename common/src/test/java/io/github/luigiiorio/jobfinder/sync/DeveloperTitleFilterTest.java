package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Almost all of them are real titles, from the job boards of December 2026. */
class DeveloperTitleFilterTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "Senior Staff Backend Engineer", "Software Engineer III", "Android Engineer", "Full-Stack Developer", "iOS Tech Lead",
            "Python Developer", "Web Developer", "Senior Product Engineer", "Lead Gameplay Programmer", "Senior C++ Engineer - Satellite Systems",
            "Lead C#/.NET Developer", "Azure Cloud Developer", "Solution Developer - Payments", "Go Developers", "COBOL/IDMS Developer", "Software Architect", "Java Team Lead",
            "Junior Softwareentwickler Backend / Cobol (m/w/d)", "Working Student Software Development", "Senior SW Engineer, Ground & Control"
    })
    void letsDevelopersIn(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Engineer II", "Founding Engineer", "Senior Engineer (Fincore)", "Senior/Staff/Principal Engineer", "Staff Engineer - Ledger",
            "Tech Lead", "Member of Technical Staff", "Senior Developer - Energy Products"
    })
    void letsGenericTitlesInIfNothingSaysThatItIsAnotherJob(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Senior Engineer, Data", "Staff Engineer - Platform", "Engineer II, Field Service", "Principal Engineer- Civil",
            "Substation Physical - Principal Engineer", "Member of Technical Staff - Post-Training", "Senior Engineer I, Mechanical Engineering"
    })
    void keepsThemOutIfTheRestOfTheTitleSaysIt(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isFalse();
    }

    /** The team is not the job. */
    @ParameterizedTest
    @ValueSource(strings = {
            "Backend Engineer, Data Platform", "Backend Engineer, Sales Tools", "Software Engineer, Security", "Software Engineer - Machine Learning",
            "Software Engineer, Test Infrastructure", "Machine Learning Software Engineer", "Embedded Software Engineer", "Backend Engineer, Password Manager",
            "Software/Data Engineer", "Backend & Platform Engineer", "Python Cloud Engineer", "Full Stack AI Engineer", "Senior AI Engineer, Agents (Python)"
    })
    void theJobCountsMoreThanTheTeam(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Data Engineer", "Data Engineer II (Python & Cloud)", "Senior Machine Learning Engineer", "AI Engineer", "Site Reliability Engineer",
            "Senior SRE", "DevOps Engineer Backend", "Platform Engineer", "Cloud Engineer", "Security Engineer, Software", "Network Engineer",
            "Mechanical Engineer", "Senior Electrical (Hardware) Engineer", "Electronics Engineer - Avionics", "Robotics Engineer",
            "Graduate ASIC Front-End Design Engineer", "Manufacturing Engineer", "Firmware Engineer", "Product Assurance Engineer", "Payroll Engineer",
            "Software Support Engineer", "Customer Engineer", "Forward Deployed Engineer", "Forward Deployed Engineer - Back-End / Full-Stack focus",
            "Solutions Engineer", "Sales Engineer", "Pre-Sales Engineer", "Solutions Architect", "Java Consultant",
            "Software Test Engineer", "Software Development Engineer in Test", "Senior Software Engineer in Test - Firmware & Systems",
            "Software Engineer, QA", "Container Vessel - Chief Engineer", "Principal Engineer HV OHL", "Cloud Engineer", "Backend QA Engineer", "Recipe Developer (all genders)", "Senior BI Developer"
    })
    void keepsOtherTechnicalJobsOut(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Engineering Manager", "Engineering Manager - Backend", "Senior Software Engineering Manager", "Director, Software Engineering",
            "Head of Software Infrastructure", "VP of Product Engineering", "Technical Recruiter, Software", "Mobile Product Manager",
            "Developer Advocate", "Developer Relations Engineer", "Developer Experience Engineer", "Software Asset Management Analyst",
            "Senior Product Marketing Manager", "AFC Analyst ", "Enterprise Account Executive DACH (f/m/d)", "Business Development Manager",
            "Senior Legal Counsel Banking Law", "Business Developer - French Speaking", "Key Business Developer, Jewellery"
    })
    void keepsTheOthersOut(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isFalse();
    }
}
