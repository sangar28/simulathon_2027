package com.simulathon.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulathon.exception.InvalidRegistrationException;
import java.util.List;
import org.junit.jupiter.api.Test;

class CollegeEligibilityValidatorTest {

    private final CollegeEligibilityValidator validator = new CollegeEligibilityValidator();

    @Test
    void rejectsSriEshwarVariantsAndSeceDomain() {
        List<String> excludedColleges = List.of(
            "Sri Eshwar College of Engineering",
            "  SRI   ESHWAR   COLLEGE OF ENGINEERING, Coimbatore  ",
            "SECE",
            "S.E.C.E. Coimbatore",
            "Sri Eswar College of Engineering",
            "Shri Eshwar",
            "Sree Eshwar College"
        );

        for (String college : excludedColleges) {
            assertThatThrownBy(() ->
                validator.validateCollegeEligibility(college, List.of("student@gmail.com"))
            )
                .isInstanceOf(InvalidRegistrationException.class)
                .hasMessageContaining("SECE");
        }

        assertThatThrownBy(() ->
            validator.validateCollegeEligibility(
                "Some Other Institute",
                List.of("student@sece.ac.in")
            )
        )
            .isInstanceOf(InvalidRegistrationException.class)
            .hasMessageContaining("email domains");
    }

    @Test
    void allowsUnrelatedCollegesWithCommonWords() {
        List<String> eligibleColleges = List.of(
            "PSG College of Technology",
            "Coimbatore Institute of Technology",
            "College of Engineering, Guindy",
            "Sri Krishna College of Engineering and Technology",
            "Kumaraguru College of Technology"
        );

        for (String college : eligibleColleges) {
            assertThatCode(() ->
                validator.validateCollegeEligibility(college, List.of("student@psgtech.ac.in"))
            ).doesNotThrowAnyException();
        }
    }
}
