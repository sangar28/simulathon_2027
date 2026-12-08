package com.simulathon.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.simulathon.dto.ParticipantQuizAttemptViewDto;
import com.simulathon.dto.ParticipantQuizOptionDto;
import com.simulathon.dto.ParticipantQuizQuestionDto;
import com.simulathon.dto.ParticipantQuizResultDto;
import com.simulathon.entity.CompetitionPhase;
import com.simulathon.entity.OptionLabel;
import com.simulathon.entity.Participant;
import com.simulathon.entity.PhaseCode;
import com.simulathon.entity.PhaseStatus;
import com.simulathon.entity.QuestionType;
import com.simulathon.entity.Quiz;
import com.simulathon.entity.QuizAttempt;
import com.simulathon.entity.QuizAttemptAnswer;
import com.simulathon.entity.QuizAttemptStatus;
import com.simulathon.entity.QuizQuestion;
import com.simulathon.entity.QuizQuestionOption;
import com.simulathon.entity.QuizStatus;
import com.simulathon.entity.Team;
import com.simulathon.entity.TeamPhaseEligibilityStatus;
import com.simulathon.entity.TeamPhaseStatus;
import com.simulathon.entity.TeamQuizResult;
import com.simulathon.exception.QuizDomainException;
import com.simulathon.repository.ParticipantRepository;
import com.simulathon.repository.PhaseShortlistDecisionRepository;
import com.simulathon.repository.QuizAttemptRepository;
import com.simulathon.repository.TeamPhaseStatusRepository;
import com.simulathon.repository.TeamQuizResultRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CompetitionQuizDomainTest {

    private static final Clock FIXED_CLOCK =
        Clock.fixed(Instant.parse("2027-02-10T05:00:00Z"), ZoneOffset.UTC);

    private CompetitionScheduleDomainService scheduleService;
    private QuizQuestionDomainService questionService;
    private Validator validator;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        scheduleService = new CompetitionScheduleDomainService(FIXED_CLOCK);
        questionService = new QuizQuestionDomainService();
        validator = Validation.buildDefaultValidatorFactory().getValidator();
        objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    @Test
    void rejectsInvalidPhaseAndQuizConfigurations() {
        CompetitionPhase badTimezonePhase = new CompetitionPhase();
        badTimezonePhase.setPhaseCode(PhaseCode.ROUND_1);
        badTimezonePhase.setDisplayOrder(1);
        badTimezonePhase.setTitle("Round 1");
        badTimezonePhase.setTimezone("Invalid/Timezone");

        assertThatThrownBy(() -> scheduleService.validatePhaseSchedule(badTimezonePhase))
            .isInstanceOf(QuizDomainException.class)
            .hasMessageContaining("Invalid timezone");

        CompetitionPhase badRound3Times = new CompetitionPhase();
        badRound3Times.setPhaseCode(PhaseCode.ROUND_3);
        badRound3Times.setDisplayOrder(3);
        badRound3Times.setTitle("Round 3 Final");
        badRound3Times.setTimezone("Asia/Kolkata");
        badRound3Times.setEventStartTime(LocalTime.of(14, 0));
        badRound3Times.setEventEndTime(LocalTime.of(10, 0));

        assertThatThrownBy(() -> scheduleService.validatePhaseSchedule(badRound3Times))
            .isInstanceOf(QuizDomainException.class)
            .hasMessageContaining("eventStartTime");
        Set<ConstraintViolation<CompetitionPhase>> phaseViolations = validator.validate(badRound3Times);
        assertThat(phaseViolations).isNotEmpty();

        Quiz invalidQuiz = validQuiz();
        invalidQuiz.setQualifyingMark(new BigDecimal("150.00"));
        assertThatThrownBy(() -> scheduleService.validateQuizConfiguration(invalidQuiz))
            .isInstanceOf(QuizDomainException.class)
            .hasMessageContaining("exceed total marks");
        assertThat(validator.validate(invalidQuiz)).isNotEmpty();

        Quiz invalidNegativeQuiz = validQuiz();
        invalidNegativeQuiz.setNegativeMarkingEnabled(false);
        invalidNegativeQuiz.setDefaultNegativeMarks(new BigDecimal("1.00"));
        assertThatThrownBy(() -> scheduleService.validateQuizConfiguration(invalidNegativeQuiz))
            .isInstanceOf(QuizDomainException.class)
            .hasMessageContaining("negative marking is disabled");
        assertThat(validator.validate(invalidNegativeQuiz)).isNotEmpty();

        Quiz invertedWindowQuiz = validQuiz();
        invertedWindowQuiz.setCloseAt(invertedWindowQuiz.getOpenAt().minusMinutes(5));
        assertThatThrownBy(() -> scheduleService.validateQuizConfiguration(invertedWindowQuiz))
            .isInstanceOf(QuizDomainException.class)
            .hasMessageContaining("closing time");
    }

    @Test
    void enforcesWindowBoundsAndKeepsActiveAttemptDeadlineImmutableAfterScheduleChange() {
        Quiz quiz = validQuiz();
        OffsetDateTime beforeOpen = quiz.getOpenAt().minusSeconds(1);
        OffsetDateTime afterClose = quiz.getCloseAt().plusSeconds(1);
        OffsetDateTime insideWindow = quiz.getOpenAt().plusMinutes(10);

        assertThatThrownBy(() -> scheduleService.computeInitialAttemptDeadline(quiz, beforeOpen))
            .isInstanceOf(QuizDomainException.class)
            .hasMessageContaining("not opened yet");

        assertThatThrownBy(() -> scheduleService.computeInitialAttemptDeadline(quiz, afterClose))
            .isInstanceOf(QuizDomainException.class)
            .hasMessageContaining("closed");

        OffsetDateTime storedDeadline = scheduleService.computeInitialAttemptDeadline(quiz, insideWindow);
        assertThat(storedDeadline).isEqualTo(insideWindow.plusMinutes(45));

        QuizAttempt activeAttempt = new QuizAttempt();
        activeAttempt.setStatus(QuizAttemptStatus.IN_PROGRESS);
        activeAttempt.setStartedAt(insideWindow);
        activeAttempt.setDurationMinutesSnapshot(quiz.getDurationMinutes());
        activeAttempt.setDeadlineAt(storedDeadline);

        // Admin later changes quiz duration & closeAt; active attempt deadline must remain unchanged
        quiz.setDurationMinutes(180);
        quiz.setCloseAt(quiz.getCloseAt().plusHours(4));

        assertThat(scheduleService.isAttemptExpired(activeAttempt, storedDeadline.minusSeconds(1))).isFalse();
        assertThat(scheduleService.isAttemptExpired(activeAttempt, storedDeadline)).isTrue();
    }

    @Test
    void rejectsInvalidQuestionDataWithoutFourOptionsOrSingleCorrectAnswer() {
        QuizQuestion twoCorrect = buildValidQuestion();
        twoCorrect.getOptions().get(0).setCorrect(true);
        twoCorrect.getOptions().get(1).setCorrect(true);

        assertThatThrownBy(() -> questionService.validateSingleChoiceQuestion(twoCorrect))
            .isInstanceOf(QuizDomainException.class)
            .hasMessageContaining("exactly one correct option");

        QuizQuestion duplicateOptionText = buildValidQuestion();
        duplicateOptionText.getOptions().get(0).setOptionText("Same Text");
        duplicateOptionText.getOptions().get(2).setOptionText("  same   text ");

        assertThatThrownBy(() -> questionService.validateSingleChoiceQuestion(duplicateOptionText))
            .isInstanceOf(QuizDomainException.class)
            .hasMessageContaining("distinct text");

        QuizQuestion missingOption = buildValidQuestion();
        missingOption.getOptions().remove(3);

        assertThatThrownBy(() -> questionService.validateSingleChoiceQuestion(missingOption))
            .isInstanceOf(QuizDomainException.class)
            .hasMessageContaining("exactly 4 options");
    }

    @Test
    void participantFacingDtosAndSerializedEntitiesNeverExposeCorrectAnswers() throws Exception {
        for (Class<?> dtoClass : List.of(
            ParticipantQuizOptionDto.class,
            ParticipantQuizQuestionDto.class,
            ParticipantQuizAttemptViewDto.class,
            ParticipantQuizResultDto.class
        )) {
            for (Field field : dtoClass.getDeclaredFields()) {
                assertThat(field.getName().toLowerCase())
                    .doesNotContain("correct")
                    .doesNotContain("answerkey")
                    .doesNotContain("explanation");
            }
        }

        QuizQuestion question = buildValidQuestion();
        QuizAttemptAnswer answer = new QuizAttemptAnswer();
        answer.setQuestion(question);
        answer.setDisplayOrder(1);
        answer.setOptionOrder("D,B,A,C");

        ParticipantQuizQuestionDto dto = questionService.toParticipantQuestionDto(answer);
        assertThat(dto.options()).extracting(ParticipantQuizOptionDto::optionLabel)
            .containsExactly(OptionLabel.D, OptionLabel.B, OptionLabel.A, OptionLabel.C);

        String dtoJson = objectMapper.writeValueAsString(dto);
        assertThat(dtoJson.toLowerCase())
            .doesNotContain("iscorrect")
            .doesNotContain("correct")
            .doesNotContain("secret answer explanation");

        String entityOptionJson = objectMapper.writeValueAsString(question.getOptions().get(1));
        assertThat(entityOptionJson.toLowerCase()).doesNotContain("correct");

        String entityQuestionJson = objectMapper.writeValueAsString(question);
        assertThat(entityQuestionJson).doesNotContain("Secret answer explanation");
    }

    @Test
    void respectsResultPublicationVisibilityForParticipantResultView() {
        ParticipantRepository participantRepo = mock(ParticipantRepository.class);
        QuizAttemptRepository attemptRepo = mock(QuizAttemptRepository.class);
        TeamQuizResultRepository teamResultRepo = mock(TeamQuizResultRepository.class);
        TeamPhaseStatusRepository phaseStatusRepo = mock(TeamPhaseStatusRepository.class);
        PhaseShortlistDecisionRepository decisionRepo = mock(PhaseShortlistDecisionRepository.class);

        TeamScoringAndShortlistService service = new TeamScoringAndShortlistService(
            participantRepo,
            attemptRepo,
            teamResultRepo,
            phaseStatusRepo,
            decisionRepo,
            FIXED_CLOCK
        );

        UUID teamId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();
        Team team = new Team();
        team.setId(teamId);
        Participant participant = new Participant();
        participant.setId(participantId);
        participant.setTeam(team);
        when(participantRepo.findById(participantId)).thenReturn(Optional.of(participant));

        Quiz quiz = validQuiz();
        quiz.setId(UUID.randomUUID());
        quiz.setResultsVisibleImmediately(false);
        quiz.setResultsPublished(false);

        ParticipantQuizResultDto hidden = service.buildParticipantResultView(quiz, participantId);
        assertThat(hidden.resultsAvailable()).isFalse();
        assertThat(hidden.individualScore()).isNull();
        assertThat(hidden.teamAverageScore()).isNull();
        assertThat(hidden.shortlistedForRound2()).isFalse();

        QuizAttempt completed = new QuizAttempt();
        completed.setAttemptNumber(1);
        completed.setStatus(QuizAttemptStatus.SUBMITTED);
        completed.setScore(new BigDecimal("82.00"));
        when(attemptRepo.findByQuizIdAndParticipantIdOrderByAttemptNumberAsc(quiz.getId(), participantId))
            .thenReturn(List.of(completed));

        TeamQuizResult teamResult = new TeamQuizResult();
        teamResult.setTeamAverageScore(new BigDecimal("74.50"));
        teamResult.setMeetsQualifyingMark(true);
        when(teamResultRepo.findByQuizIdAndTeamId(quiz.getId(), teamId)).thenReturn(Optional.of(teamResult));

        TeamPhaseStatus r1Status = new TeamPhaseStatus();
        r1Status.setEligibilityStatus(TeamPhaseEligibilityStatus.SHORTLISTED);
        r1Status.setShortlistedForNextRound(true);
        when(phaseStatusRepo.findByTeamIdAndPhaseId(teamId, quiz.getPhase().getId()))
            .thenReturn(Optional.of(r1Status));

        quiz.setResultsPublished(true);
        ParticipantQuizResultDto published = service.buildParticipantResultView(quiz, participantId);
        assertThat(published.resultsAvailable()).isTrue();
        assertThat(published.individualScore()).isEqualByComparingTo("82.00");
        assertThat(published.teamAverageScore()).isEqualByComparingTo("74.50");
        assertThat(published.shortlistedForRound2()).isTrue();
    }

    private Quiz validQuiz() {
        OffsetDateTime base = OffsetDateTime.ofInstant(FIXED_CLOCK.instant(), ZoneOffset.UTC);
        CompetitionPhase phase = new CompetitionPhase();
        phase.setId(UUID.randomUUID());
        phase.setPhaseCode(PhaseCode.ROUND_1);
        phase.setDisplayOrder(1);
        phase.setTitle("Round 1 Olympiad");
        phase.setTimezone("Asia/Kolkata");
        phase.setStatus(PhaseStatus.OPEN);
        phase.setEnabled(true);
        phase.setStartAt(base.minusHours(1));
        phase.setEndAt(base.plusHours(5));

        Quiz quiz = new Quiz();
        quiz.setPhase(phase);
        quiz.setTitle("Round 1 Quiz");
        quiz.setStatus(QuizStatus.OPEN);
        quiz.setDurationMinutes(45);
        quiz.setOpenAt(base);
        quiz.setCloseAt(base.plusHours(3));
        quiz.setTotalMarks(new BigDecimal("100.00"));
        quiz.setDefaultMarksPerQuestion(new BigDecimal("4.00"));
        quiz.setQualifyingMark(new BigDecimal("60.00"));
        quiz.setNegativeMarkingEnabled(false);
        quiz.setDefaultNegativeMarks(BigDecimal.ZERO);
        quiz.setMaxAttempts(1);
        return quiz;
    }

    private QuizQuestion buildValidQuestion() {
        QuizQuestion question = new QuizQuestion();
        question.setId(UUID.randomUUID());
        question.setQuestionOrder(1);
        question.setCategory("Control Systems");
        question.setQuestionType(QuestionType.SINGLE_CHOICE);
        question.setQuestionText("What is the Laplace transform of unit impulse?");
        question.setQuestionHash(questionService.computeQuestionHash("What is the Laplace transform of unit impulse?"));
        question.setMarks(new BigDecimal("4.00"));
        question.setNegativeMarks(BigDecimal.ZERO);
        question.setExplanation("Secret answer explanation");

        for (OptionLabel label : OptionLabel.values()) {
            QuizQuestionOption option = new QuizQuestionOption();
            option.setId(UUID.randomUUID());
            option.setOptionLabel(label);
            option.setOptionOrder(label.getDefaultOrder());
            option.setOptionText("Choice " + label.name());
            option.setCorrect(label == OptionLabel.B);
            question.addOption(option);
        }
        return question;
    }
}
