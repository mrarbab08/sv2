package com.simplify.service.classroom;

import com.simplify.config.JwtAuthenticationDetails;
import com.simplify.entity.User;
import com.simplify.repository.AcademicYearRepository;
import com.simplify.repository.CampusCategoryRepository;
import com.simplify.repository.CampusRepository;
import com.simplify.repository.DistrictQuarterRepository;
import com.simplify.repository.DistrictRepository;
import com.simplify.repository.ObservationRatingRepository;
import com.simplify.repository.ObservationRepository;
import com.simplify.repository.ObservationSettingRepository;
import com.simplify.repository.ObservationTeacherAliasRepository;
import com.simplify.repository.ObservationTeacherProfileRepository;
import com.simplify.repository.ObservationTemplateDraftRepository;
import com.simplify.repository.ObservationTemplateRepository;
import com.simplify.repository.ObservationTemplateVersionRepository;
import com.simplify.repository.ObservationUploadRepository;
import com.simplify.repository.TeacherRepository;
import com.simplify.repository.UserRepository;
import com.simplify.repository.UserRoleAssignmentRepository;
import com.simplify.service.user.CurrentUserService;
import com.simplify.service.security.AccessScopeService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClassroomObservationViewerTest {

    private static ClassroomObservationService service(CurrentUserService currentUserService) {
        return new ClassroomObservationService(
                mock(ObservationTemplateRepository.class),
                mock(ObservationRepository.class),
                mock(ObservationRatingRepository.class),
                mock(CampusRepository.class),
                mock(CampusCategoryRepository.class),
                mock(TeacherRepository.class),
                mock(UserRepository.class),
                mock(UserRoleAssignmentRepository.class),
                mock(DistrictRepository.class),
                mock(AcademicYearRepository.class),
                mock(DistrictQuarterRepository.class),
                mock(ObservationTemplateVersionRepository.class),
                mock(ObservationTemplateDraftRepository.class),
                mock(ObservationSettingRepository.class),
                mock(ObservationUploadRepository.class),
                mock(ObservationTeacherProfileRepository.class),
                mock(ObservationTeacherAliasRepository.class),
                currentUserService,
                mock(AccessScopeService.class));
    }

    private static CurrentUserService userWithRole(String roleName, Integer districtId) {
        CurrentUserService currentUserService = mock(CurrentUserService.class);
        User user = new User();
        user.setUserId(1);
        user.setEmail("user@example.com");
        user.setDisplayName("Test User");
        when(currentUserService.getCurrentUser()).thenReturn(Optional.of(user));
        when(currentUserService.getCurrentJwtDetails()).thenReturn(Optional.of(
                new JwtAuthenticationDetails(roleName, null, null, null, districtId, null, null)));
        when(currentUserService.getCurrentUserActiveAssignments()).thenReturn(List.of());
        return currentUserService;
    }

    @Test
    void districtLessSuperAdminIsAllowed() {
        ClassroomObservationService.Viewer viewer = service(userWithRole("SuperAdmin", null)).viewer();
        assertNull(viewer.districtId());
        assertEquals("district", viewer.mode());
    }

    @Test
    void superAdminWithDistrictKeepsDistrict() {
        ClassroomObservationService.Viewer viewer = service(userWithRole("SuperAdmin", 3)).viewer();
        assertEquals(3, viewer.districtId());
        assertEquals("district", viewer.mode());
    }

    @Test
    void districtLessDistrictAdminIsDenied() {
        assertThrows(ClassroomObservationForbiddenException.class,
                () -> service(userWithRole("DistrictAdmin", null)).viewer());
    }

    @Test
    void districtLessTeacherIsDenied() {
        assertThrows(ClassroomObservationForbiddenException.class,
                () -> service(userWithRole("Teacher", null)).viewer());
    }

    @Test
    void unknownRoleIsDeniedEvenWithDistrict() {
        assertThrows(ClassroomObservationForbiddenException.class,
                () -> service(userWithRole("MysteryRole", 1)).viewer());
    }
}
