package com.carwash.security;

import com.carwash.constant.AdminRole;
import com.carwash.entity.Admin;
import com.carwash.entity.Member;
import com.carwash.entity.Vehicle;
import com.carwash.repository.MemberRepository;
import com.carwash.repository.VehicleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 車輛擁有者檢查與檔案刪除的角色權限，走真正的 Security filter chain */
@SpringBootTest
class MemberResourceAccessIntegrationTest extends AbstractAdminTotpIntegrationTest {

    private static final String BODY = "{\"plateNumber\":\"NEW-1234\",\"brand\":\"改過\"}";

    @Autowired
    MemberRepository memberRepository;
    @Autowired
    VehicleRepository vehicleRepository;
    @Autowired
    JwtTokenProvider jwtTokenProvider;

    private Member alice;
    private Member bob;
    private Vehicle bobCar;

    @BeforeEach
    void setUpMembers() {
        alice = newMember("alice");
        bob = newMember("bob");
        bobCar = vehicleRepository.save(Vehicle.builder().member(bob).plateNumber("BOB-1234").brand("原本").build());
    }

    @AfterEach
    void cleanUp() {
        vehicleRepository.delete(bobCar);
        memberRepository.deleteById(alice.getId());
        memberRepository.deleteById(bob.getId());
    }

    private Member newMember(String name) {
        return memberRepository.save(Member.builder()
                .username("it_" + name + "_" + UUID.randomUUID().toString().substring(0, 8)).password("x").build());
    }

    private String token(Member m) {
        return "Bearer " + jwtTokenProvider.generateToken(UserPrincipal.fromMember(m));
    }

    private String vehicleUrl(Member pathMember) {
        return "/api/members/" + pathMember.getId() + "/vehicles/" + bobCar.getId();
    }

    @Test
    void memberCannotUpdateOthersVehicleThroughOwnPath() throws Exception {
        mvc.perform(put(vehicleUrl(alice)).header("Authorization", token(alice))
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());

        assertThat(vehicleRepository.findById(bobCar.getId()).orElseThrow().getPlateNumber()).isEqualTo("BOB-1234");
    }

    @Test
    void memberCannotDeleteOthersVehicleThroughOwnPath() throws Exception {
        mvc.perform(delete(vehicleUrl(alice)).header("Authorization", token(alice))).andExpect(status().isForbidden());

        assertThat(vehicleRepository.findById(bobCar.getId()).orElseThrow().getDeleted()).isZero();
    }

    @Test
    void ownerCanUpdateAndDeleteOwnVehicle() throws Exception {
        mvc.perform(put(vehicleUrl(bob)).header("Authorization", token(bob))
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isOk());
        assertThat(vehicleRepository.findById(bobCar.getId()).orElseThrow().getPlateNumber()).isEqualTo("NEW-1234");

        mvc.perform(delete(vehicleUrl(bob)).header("Authorization", token(bob))).andExpect(status().isOk());
        assertThat(vehicleRepository.findById(bobCar.getId()).orElseThrow().getDeleted()).isEqualTo(1);
    }

    @Test
    void memberCannotDeleteUploadedFiles() throws Exception {
        for (String bucket : new String[]{"carwash-service-images", "carwash-review-images", "carwash-member-avatars"}) {
            mvc.perform(delete("/api/files").param("url", "http://localhost:9000/" + bucket + "/a.jpg")
                    .header("Authorization", token(alice))).andExpect(status().isForbidden());
        }
    }

    @Test
    void employeeCannotDeleteUploadedFiles() throws Exception {
        Admin employee = createAdmin(AdminRole.EMPLOYEE);
        mvc.perform(delete("/api/files").param("url", "http://localhost:9000/carwash-service-images/a.jpg")
                .header("Authorization", "Bearer " + jwtTokenProvider.generateToken(UserPrincipal.fromAdmin(employee))))
                .andExpect(status().isForbidden());
    }

    @Test
    void backofficeRolesPassAuthorizationForFileDelete() throws Exception {
        for (AdminRole role : new AdminRole[]{AdminRole.STAFF, AdminRole.MANAGER, AdminRole.ADMIN}) {
            Admin admin = createAdmin(role);
            // 網址不是本站檔案：通過權限後由服務層回 400，不會連到 MinIO
            mvc.perform(delete("/api/files").param("url", "http://evil.example/x.jpg")
                    .header("Authorization", "Bearer " + jwtTokenProvider.generateToken(UserPrincipal.fromAdmin(admin))))
                    .andExpect(status().isBadRequest());
        }
    }
}
