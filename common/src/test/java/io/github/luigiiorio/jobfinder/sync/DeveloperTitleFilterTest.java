package io.github.luigiiorio.jobfinder.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;

import org.junit.jupiter.api.Test;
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
            "Tech Lead", "Member of Technical Staff", "Senior Developer - Energy Products", "Senior Engineer, Data", "Staff Engineer - Platform",
            "Member of Technical Staff - Post-Training", "Staff Engineer, Site Reliability"
    })
    void letsGenericTitlesInIfNothingSaysThatItIsAnotherJob(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Engineer II, Field Service", "Principal Engineer- Civil", "Substation Physical - Principal Engineer", "Senior Engineer, Data Center", "Senior Engineer I, Mechanical Engineering"
    })
    void keepsThemOutIfTheRestOfTheTitleSaysIt(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isFalse();
    }

    /** It is written by somebody else: a very long one must not keep the collection busy. */
    @Test
    void aVeryLongTitleIsNotSlow() {
        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> DeveloperTitleFilter.matches("Data" + " ".repeat(20_000) + "Engineer" + " & x".repeat(5_000)));
    }

    /** The team is of engineers, the job is not. */
    @ParameterizedTest
    @ValueSource(strings = {
            "Account Executive, Data Engineering", "Sales Development Representative - Data Engineering", "Customer Success, Platform Engineering", "Product Owner - Data Engineering",
            "Legal Counsel, AI Engineering", "Executive Assistant, AI Engineering", "Trainer Data Engineering", "Lead Product Designer | Platform Engineering",
            "AI Scientist - Agentic Engineering", "Sales Executive, Cloud Engineering"
    })
    void keepsWhoOnlyWorksWithEngineersOut(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isFalse();
    }

    /** They write code too: data, artificial intelligence, and what the software runs on. */
    @ParameterizedTest
    @ValueSource(strings = {
            "Data Engineer", "Data Engineer II (Python & Cloud)", "Senior Analytics Engineer", "Azure Data Engineer with Databricks", "Database Reliability Engineer - Core Team",
            "Senior Machine Learning Engineer", "AI Engineer", "Applied AI Engineer, Enterprise", "GenAI/ML Engineer", "Computer Vision Engineer", "ML Ops Engineer",
            "Machine Learning Research Engineer – Visual Navigation", "Research Engineer, Production Model Post-Training", "Research Engineer (Agents)",
            "Site Reliability Engineer", "Senior SRE", "Senior/Principal DevOps", "DevOps Engineer Backend", "DevOps Lead EMEA", "Platform Engineer", "Cloud Engineer",
            "Network / DevOps Engineer", "(Senior) Infrastructure & Security Engineer", "Kubernetes Engineer", "Embedded Linux Engineer", "Systems Engineer - Platform / SRE (Kubernetes/GCP)",
            "2027 - Internship, Data Engineering", "Senior DevEx Engineer", "Developer Experience Engineer", "Senior Salesforce Engineer", "Algorithm Engineer",
            "AI Forward Deployed Engineer", "Forward Deployed Engineer - Back-End / Full-Stack focus", "Forward-Deployed Engineer",
            "QA Automation Engineer (Python)", "Software Engineer, Semiconductors", "Backend Engineer - Semiconductor Platform", "SDET", "Senior SDET", "Software Development Engineer in Test", "Senior Software Engineer in Test - Firmware & Systems", "Software Engineer, QA",
            "C++ Tech Lead (VMS, Warsaw)", "AI Technical Lead", "Tech Lead, Machine Learning (Real-time AI)"
    })
    void letsTheOtherEngineersWhoWriteCodeIn(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Webentwickler (m/w/d)", "Anwendungsentwickler:in", "Entwickler Java", "Odoo-Entwickler/in (m/w/d)", "Senior Full-Stack-Entwickler", "Programmierer (m/w/d) C#", "Systementwickler", "Mjukvaruingenjör", "Ohjelmistosuunnittelija",
            "Ausbildung Fachinformatiker für Anwendungsentwicklung (m/w/d)", "Cloud-Ingenieur (m/w/d)",
            "Développeur C++ H/F", "Développeur(euse) JavaScript expérimenté(e)", "Développeuse Full-Stack", "Ingénieur logiciel", "Ingénieur Logiciel embarqué (H/F)",
            "Ingénieure DevOps", "Ingénieur(e) DevOps/cloud expérimenté(e)", "Ingénieur Cloud GCP (H/F)", "Ingénieur études et développement", "Architecte Logiciel - F/H",
            "Desarrollador Backend", "Ingeniero de Software", "Sviluppatore Java", "Softwareontwikkelaar", "Programista Java", "Systemutvecklare"
    })
    void letsDevelopersInAlsoInTheOtherLanguages(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Hardwareentwickler - Elektronik", "Senior Entwicklungsingenieur Konstruktion (m/w/d)", "CNC-Programmierer (m/w/d)", "Vertriebsingenieur Robotik Ostdeutschland",
            "Ingenieur Automatisierungstechnik / Automatisierungstechniker (m/w/d)", "Teamleiter Softwareentwicklung", "Abteilungsleiter Softwareentwicklung", "Gruppenleiter Softwareentwicklung", "Entwicklungsleiter Software", "Trainingsentwickler Talgo 230 (m/w/d)",
            "Ingénieur Mécanique (H/F)", "Ingénieur Support Client Logiciel (F/H)", "Ingénieur Sécurité Réseaux (H/F)", "Développeur commercial", "Développeur d'affaires",
            "Architecte Cloud & DevOps - F/H", "Principal, Architecte Data & IA", "Representante de Desarrollo de Ventas", "Affärsutvecklare",
            "Développeur Foncier", "Développeur immobilier", "Développeur Grands Comptes", "Développeur de projets éoliens", "Développeur réseau franchise",
            "Vastgoedontwikkelaar", "Projectontwikkelaar", "Productontwikkelaar", "Entwickler Immobilien", "Entwickler Getriebe", "Entwickler Fahrwerk", "Entwickler Antriebstechnik",
            "Sviluppatore di rete vendita", "Programmatore di Produzione"
    })
    void keepsTheOtherJobsOutAlsoInTheOtherLanguages(String title) {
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
            "Data Architect", "AI & Data Architect", "Cloud Solutions Architect", "Specialist Solutions Architect - Data Engineering", "Data Scientist", "Data Center Engineer", "Data-Center Engineer",
            "Cloud and Sales Engineer", "AI & Solutions Engineer", "Platform & Customer Engineer", "Cloud Engineer (Presales)", "Data Engineer - Presales", "Cloud Engineer, Technical Support",
            "Railway Infrastructure Engineer", "Water Infrastructure Engineer", "Infrastructure Engineer (Civil)", "Senior Engineer, Infrastructure (Highways)", "Offshore Platform Engineer",
            "Infrastructure Engineer, Liquid Cooling", "Data Cabling Engineer",
            "Data Center Infrastructure Engineer", "Security Engineer, Software", "Cloud Security Engineer", "Network Engineer", "Cloud Support Engineer", "AI Support Engineer",
            "AI Solutions Engineer", "Senior DevOps Support Engineer", "Threat Research Engineer, Security Factory", "Systems Engineer", "SEO Technical Lead",
            "Engineer II, MEMS Development", "Sr. Engineer, Layout Design", "Engineer II, Analog Mixed-Signal Design", "Senior Engineer, Semiconductor Design",
            "Mechanical Engineer", "Senior Electrical (Hardware) Engineer", "Electronics Engineer - Avionics", "Robotics Engineer",
            "Graduate ASIC Front-End Design Engineer", "Manufacturing Engineer", "Firmware Engineer", "Product Assurance Engineer", "Payroll Engineer",
            "Software Support Engineer", "Customer Engineer", "Field Application Engineer",
            "Solutions Engineer", "Sales Engineer", "Pre-Sales Engineer", "Solutions Architect", "Java Consultant", "Management Consultant - Data Engineering",
            "Software Test Engineer", "Backend QA Engineer", "Container Vessel - Chief Engineer", "Principal Engineer HV OHL", "Recipe Developer (all genders)", "Senior BI Developer"
    })
    void keepsOtherTechnicalJobsOut(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Full Stack Engineer - Vice President", "AI Engineer – Technology – VP"})
    void inABankVicePresidentIsALevel(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Engineering Manager", "Engineering Manager - Backend", "Senior Software Engineering Manager", "Director, Software Engineering",
            "Head of Software Infrastructure", "VP of Product Engineering", "Technical Recruiter, Software", "Mobile Product Manager",
            "(Senior) Manager – AI Automation & Integration Engineer", "Site Reliability Engineering Manager", "Developer Advocate", "Developer Relations Engineer", "Software Asset Management Analyst",
            "Senior Product Marketing Manager", "AFC Analyst ", "Enterprise Account Executive DACH (f/m/d)", "Business Development Manager",
            "Senior Legal Counsel Banking Law", "Business Developer - French Speaking", "Key Business Developer, Jewellery"
    })
    void keepsTheOthersOut(String title) {
        assertThat(DeveloperTitleFilter.matches(title)).isFalse();
    }
}
