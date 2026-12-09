package com.simulathon.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.simulathon.entity.Admin;
import com.simulathon.entity.AdminRole;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.Participant;
import com.simulathon.entity.ParticipantRole;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.repository.AdminRepository;
import com.simulathon.repository.CompetitionPhaseRepository;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.PhaseShortlistDecisionRepository;
import com.simulathon.repository.QuizAttemptRepository;
import com.simulathon.repository.QuizRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.repository.TeamQuizResultRepository;
import com.simulathon.repository.TeamRepository;
import com.simulathon.security.JwtService;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "DB_URL=jdbc:h2:mem:admin_team_monitoring_integration;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "DB_USERNAME=sa",
    "DB_PASSWORD=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.flyway.enabled=false",
    "app.quiz.expiry-sweeper.enabled=false",
    "app.security.jwt.secret=simulathon-test-jwt-signing-key-minimum-64-bytes-long-for-security!"
})
class AdminTeamMonitoringControllerIntegrationTest {

    private static final String XLSX_MIME =
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private ParticipantRepository participantRepository;

    @Autowired
    private CompetitionPhaseRepository phaseRepository;

    @Autowired
    private TeamPhaseStatusRepository teamPhaseStatusRepository;

    @Autowired
    private PhaseShortlistDecisionRepository decisionRepository;

    @Autowired
    private TeamQuizResultRepository teamQuizResultRepository;

    @Autowired
    private QuizAttemptRepository attemptRepository;

    @Autowired
    private QuizRepository quizRepository;

    private String superAdminToken;
    private String regularAdminToken;
    private String participantToken;

    @BeforeEach
    void setUp() {
        decisionRepository.deleteAll();
        teamPhaseStatusRepository.deleteAll();
        teamQuizResultRepository.deleteAll();
        attemptRepository.deleteAll();
        quizRepository.deleteAll();
        phaseRepository.deleteAll();
        participantRepository.deleteAll();
        teamRepository.deleteAll();
        adminRepository.deleteAll();

        Admin superAdmin = new Admin();
        superAdmin.setUsername("root_super_admin");
        superAdmin.setPasswordHash("$2a$12$dummySuperHashForMonitoringTests123456789012345");
        superAdmin.setRole(AdminRole.SUPER_ADMIN);
        superAdmin.setActive(true);
        superAdmin = adminRepository.saveAndFlush(superAdmin);

        Admin regularAdmin = new Admin();
        regularAdmin.setUsername("ops_regular_admin");
        regularAdmin.setPasswordHash("$2a$12$dummyRegularHashForMonitoringTests1234567890123");
        regularAdmin.setRole(AdminRole.ADMIN);
        regularAdmin.setActive(true);
        regularAdmin = adminRepository.saveAndFlush(regularAdmin);

        superAdminToken = jwtService.generateAdminToken(superAdmin);
        regularAdminToken = jwtService.generateAdminToken(regularAdmin);
    }

    @Test
    void enforcesAuthenticationAndAllowsBothAdminAndSuperAdmin() throws Exception {
        Team team = createTeam("TH27-SIM-0001", "Aero Dynamics", "PSG College of Technology", 3);
        Participant leader = participantRepository.findByTeamIdOrderByRoleAscFullNameAsc(team.getId()).getFirst();
        participantToken = jwtService.generateParticipantToken(leader, team);

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/admin/teams"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/teams/" + team.getId()))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/teams/export"))
            .andExpect(status().isUnauthorized());

        // Participant -> 403
        mockMvc.perform(get("/api/v1/admin/teams")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/teams/" + team.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/teams/export")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + participantToken))
            .andExpect(status().isForbidden());

        // Regular ADMIN -> 200
        mockMvc.perform(get("/api/v1/admin/teams")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalRegisteredTeams").value(1));

        // SUPER_ADMIN -> 200
        mockMvc.perform(get("/api/v1/admin/teams")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalRegisteredTeams").value(1));
    }

    @Test
    void listsPaginatesSearchesFiltersAndSortsTeamsAccurately() throws Exception {
        createTeam("TH27-SIM-0001", "Torque Titans", "PSG College of Technology", 3);
        createTeam("TH27-SIM-0002", "Fluid Innovators", "Coimbatore Institute of Technology", 4);
        createTeam("TH27-SIM-0003", "Gear Force", "PSG College of Technology", 3);

        // Page 0 size 2
        mockMvc.perform(get("/api/v1/admin/teams")
                .param("page", "0")
                .param("size", "2")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalRegisteredTeams").value(3))
            .andExpect(jsonPath("$.totalParticipants").value(10))
            .andExpect(jsonPath("$.totalColleges").value(2))
            .andExpect(jsonPath("$.availableColleges", containsInAnyOrder(
                "Coimbatore Institute of Technology",
                "PSG College of Technology"
            )))
            .andExpect(jsonPath("$.filteredTeamsCount").value(3))
            .andExpect(jsonPath("$.totalPages").value(2))
            .andExpect(jsonPath("$.teams", hasSize(2)))
            .andExpect(jsonPath("$.teams[0].teamRegistrationId").value("TH27-SIM-0001"))
            .andExpect(jsonPath("$.teams[0].memberCount").value(3))
            .andExpect(jsonPath("$.teams[1].teamRegistrationId").value("TH27-SIM-0002"))
            .andExpect(jsonPath("$.teams[1].memberCount").value(4));

        // Search by team name
        mockMvc.perform(get("/api/v1/admin/teams")
                .param("search", "gear")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.filteredTeamsCount").value(1))
            .andExpect(jsonPath("$.teams[0].teamRegistrationId").value("TH27-SIM-0003"));

        // Search by registration ID + college filter
        mockMvc.perform(get("/api/v1/admin/teams")
                .param("search", "0001")
                .param("college", "PSG College of Technology")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.filteredTeamsCount").value(1))
            .andExpect(jsonPath("$.teams[0].teamName").value("Torque Titans"));

        // Sort descending by teamName
        mockMvc.perform(get("/api/v1/admin/teams")
                .param("college", "PSG College of Technology")
                .param("sortBy", "TEAM_NAME")
                .param("sortDir", "DESC")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.teams", hasSize(2)))
            .andExpect(jsonPath("$.teams[0].teamName").value("Torque Titans"))
            .andExpect(jsonPath("$.teams[1].teamName").value("Gear Force"));

        // Invalid page size -> 400
        mockMvc.perform(get("/api/v1/admin/teams")
                .param("size", "0")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
            .andExpect(status().isBadRequest());
    }

    @Test
    void returnsCompleteTeamDetailRosterAndPhaseStatusesWithoutPasswordHashes() throws Exception {
        Team team = createTeam("TH27-SIM-0010", "Precision Builders", "Kumaraguru College of Technology", 4);

        CompetitionPhase round1 = new CompetitionPhase();
        round1.setPhaseCode(PhaseCode.ROUND_1);
        round1.setDisplayOrder(1);
        round1.setTitle("Round 1 — Engineering Olympiad");
        round1.setTimezone("Asia/Kolkata");
        round1.setStatus(PhaseStatus.OPEN);
        round1.setEnabled(true);
        round1 = phaseRepository.saveAndFlush(round1);

        TeamPhaseStatus phaseStatus = new TeamPhaseStatus();
        phaseStatus.setTeam(team);
        phaseStatus.setPhase(round1);
        phaseStatus.setEligibilityStatus(TeamPhaseEligibilityStatus.SHORTLISTED);
        phaseStatus.setShortlistedForNextRound(true);
        phaseStatus.setEvaluationScore(new BigDecimal("36.50"));
        phaseStatus.setDecidedAt(OffsetDateTime.now(ZoneOffset.UTC));
        teamPhaseStatusRepository.saveAndFlush(phaseStatus);

        mockMvc.perform(get("/api/v1/admin/teams/" + team.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.teamRegistrationId").value("TH27-SIM-0010"))
            .andExpect(jsonPath("$.teamName").value("Precision Builders"))
            .andExpect(jsonPath("$.collegeName").value("Kumaraguru College of Technology"))
            .andExpect(jsonPath("$.memberCount").value(4))
            .andExpect(jsonPath("$.leader.role").value("LEADER"))
            .andExpect(jsonPath("$.members", hasSize(4)))
            .andExpect(jsonPath("$.members[0].role").value("LEADER"))
            .andExpect(jsonPath("$.phaseStatuses", hasSize(1)))
            .andExpect(jsonPath("$.phaseStatuses[0].phaseCode").value("ROUND_1"))
            .andExpect(jsonPath("$.phaseStatuses[0].eligibilityStatus").value("SHORTLISTED"))
            .andExpect(jsonPath("$.phaseStatuses[0].shortlistedForNextRound").value(true))
            .andExpect(content().string(not(containsString("passwordHash"))))
            .andExpect(content().string(not(containsString("$2a$12$"))));

        mockMvc.perform(get("/api/v1/admin/teams/" + UUID.randomUUID())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
            .andExpect(status().isNotFound());
    }

    @Test
    void exportsValidExcelWorkbookWithOneRowPerMemberAndRespectsFilters() throws Exception {
        createTeam("TH27-SIM-0001", "Alpha Motors", "PSG College of Technology", 3);
        createTeam("TH27-SIM-0002", "=FormulaCheck", "NIT Trichy", 4);

        // Unfiltered export -> header + 7 member rows
        MvcResult fullResult = mockMvc.perform(get("/api/v1/admin/teams/export")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, containsString(XLSX_MIME)))
            .andExpect(header().string(
                HttpHeaders.CONTENT_DISPOSITION,
                containsString("thiran-2027-registered-teams.xlsx")
            ))
            .andReturn();

        try (XSSFWorkbook wb = new XSSFWorkbook(
            new ByteArrayInputStream(fullResult.getResponse().getContentAsByteArray())
        )) {
            Sheet sheet = wb.getSheet("Registered Teams");
            assertThat(sheet).isNotNull();
            assertThat(sheet.getPhysicalNumberOfRows()).isEqualTo(8); // 1 header + 3 + 4 members

            Row header = sheet.getRow(0);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("Team Registration ID");
            assertThat(header.getCell(1).getStringCellValue()).isEqualTo("Team Name");
            assertThat(header.getCell(9).getStringCellValue()).isEqualTo("Member Role");

            // Check formula prefix sanitization on row belonging to "=FormulaCheck"
            Row secondTeamRow = sheet.getRow(4);
            assertThat(secondTeamRow.getCell(0).getStringCellValue()).isEqualTo("TH27-SIM-0002");
            assertThat(secondTeamRow.getCell(1).getStringCellValue()).isEqualTo("'=FormulaCheck");
        }

        // Filtered export -> only PSG College of Technology (header + 3 rows)
        MvcResult filteredResult = mockMvc.perform(get("/api/v1/admin/teams/export")
                .param("college", "PSG College of Technology")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken))
            .andExpect(status().isOk())
            .andExpect(header().string(
                HttpHeaders.CONTENT_DISPOSITION,
                containsString("thiran-2027-registered-teams-filtered.xlsx")
            ))
            .andReturn();

        try (XSSFWorkbook wb = new XSSFWorkbook(
            new ByteArrayInputStream(filteredResult.getResponse().getContentAsByteArray())
        )) {
            Sheet sheet = wb.getSheet("Registered Teams");
            assertThat(sheet.getPhysicalNumberOfRows()).isEqualTo(4); // 1 header + 3 members
        }
    }

    @Test
    void handlesEmptyDatabaseCleanlyForListingAndExport() throws Exception {
        mockMvc.perform(get("/api/v1/admin/teams")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalRegisteredTeams").value(0))
            .andExpect(jsonPath("$.totalParticipants").value(0))
            .andExpect(jsonPath("$.totalColleges").value(0))
            .andExpect(jsonPath("$.totalPages").value(0))
            .andExpect(jsonPath("$.teams", hasSize(0)));

        MvcResult emptyExport = mockMvc.perform(get("/api/v1/admin/teams/export")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + regularAdminToken))
            .andExpect(status().isOk())
            .andReturn();

        try (XSSFWorkbook wb = new XSSFWorkbook(
            new ByteArrayInputStream(emptyExport.getResponse().getContentAsByteArray())
        )) {
            Sheet sheet = wb.getSheet("Registered Teams");
            assertThat(sheet).isNotNull();
            assertThat(sheet.getPhysicalNumberOfRows()).isEqualTo(1); // Header row only
        }
    }

    private Team createTeam(String regId, String teamName, String collegeName, int size) {
        Team team = new Team();
        team.setTeamRegistrationId(regId);
        team.setTeamName(teamName);
        team.setCollegeName(collegeName);
        team = teamRepository.saveAndFlush(team);

        List<Participant> saved = new ArrayList<>();
        String slug = regId.toLowerCase().replaceAll("[^a-z0-9]", "");
        for (int i = 0; i < size; i++) {
            Participant p = new Participant();
            p.setTeam(team);
            p.setFullName(i == 0 ? "Leader " + regId : "Member " + i + " " + regId);
            p.setEmail((i == 0 ? "leader." : "member" + i + ".") + slug + "@college.edu.in");
            p.setPhone("987654321" + i);
            p.setDepartment(i == 0 ? "Mechanical" : "Mechatronics");
            p.setPasswordHash("$2a$12$dummyParticipantHashForTestingOnly123456789012");
            p.setRole(i == 0 ? ParticipantRole.LEADER : ParticipantRole.MEMBER);
            saved.add(participantRepository.saveAndFlush(p));
        }
        return team;
    }
}
