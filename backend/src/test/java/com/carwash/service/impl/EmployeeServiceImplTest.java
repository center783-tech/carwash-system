package com.carwash.service.impl;

import com.carwash.entity.Employee;
import com.carwash.exception.BusinessException;
import com.carwash.repository.EmployeeRepository;
import com.carwash.repository.EmployeeScheduleRepository;
import com.carwash.repository.ServiceItemRepository;
import com.carwash.service.LoginAttemptService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceImplTest {

    @Mock private EmployeeRepository employeeRepository;
    @Mock private ServiceItemRepository serviceItemRepository;
    @Mock private EmployeeScheduleRepository scheduleRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private LoginAttemptService loginAttemptService;

    @InjectMocks
    private EmployeeServiceImpl employeeService;

    private Employee employee;

    @BeforeEach
    void setUp() {
        employee = Employee.builder().id(1L).name("小明").status(1).build();
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        lenient().when(employeeRepository.save(any(Employee.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void updateStatus_disable_deletesAllSchedules() {
        Employee result = employeeService.updateStatus(1L, 0);

        assertThat(result.getStatus()).isEqualTo(0);
        verify(scheduleRepository).deleteByEmployeeId(1L);
    }

    @Test
    void updateStatus_enable_keepsSchedules() {
        employee.setStatus(0);

        Employee result = employeeService.updateStatus(1L, 1);

        assertThat(result.getStatus()).isEqualTo(1);
        verify(scheduleRepository, never()).deleteByEmployeeId(any());
    }

    @Test
    void updatePin_storesHash_andBlankClears() {
        when(passwordEncoder.encode("1234")).thenReturn("hashed");

        assertThat(employeeService.updatePin(1L, "1234").getPinHash()).isEqualTo("hashed");
        assertThat(employeeService.updatePin(1L, " ").getPinHash()).isNull();
    }

    @Test
    void verifyPin_noPinSet_alwaysPasses() {
        employeeService.verifyPin(1L, null);

        verifyNoInteractions(passwordEncoder, loginAttemptService);
    }

    @Test
    void verifyPin_wrong_recordsFailure() {
        employee.setPinHash("hashed");
        when(passwordEncoder.matches("0000", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> employeeService.verifyPin(1L, "0000"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("PIN 碼錯誤");
        verify(loginAttemptService).checkNotLocked(anyString(), anyString());
        verify(loginAttemptService).recordFailure("employee-pin", "1");
    }

    @Test
    void verifyPin_correct_resetsFailures() {
        employee.setPinHash("hashed");
        when(passwordEncoder.matches("1234", "hashed")).thenReturn(true);

        employeeService.verifyPin(1L, "1234");

        verify(loginAttemptService).reset("employee-pin", "1");
        verify(loginAttemptService, never()).recordFailure(anyString(), anyString());
    }
}
