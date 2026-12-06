package com.carwash.security;

import com.carwash.constant.SecurityConstants;
import com.carwash.repository.AdminRepository;
import com.carwash.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final MemberRepository memberRepository;
    private final AdminRepository adminRepository;

    /**
     * 驗證 JWT 時用：依 token 內的 role 與使用者 id 只查對應的表。
     * 會員帳號是「每間分店內」才唯一，同名帳號可以存在不同分店，所以不能再靠 username 查；
     * 兩張表的 id 也是各自的序列，一定要連 role 一起比對。
     */
    public UserDetails loadByIdAndRole(Long id, String role) {
        if (SecurityConstants.ROLE_MEMBER.equals(role)) {
            return memberRepository.findById(id)
                    .map(UserPrincipal::fromMember)
                    .orElseThrow(() -> new UsernameNotFoundException("找不到使用者: " + id));
        }
        return adminRepository.findById(id)
                .map(UserPrincipal::fromAdmin)
                .filter(p -> p.getRole().equals(role))
                .orElseThrow(() -> new UsernameNotFoundException("找不到使用者: " + id));
    }

    /** 登入流程自己驗證密碼，不走 Spring 的 UserDetailsService；只保留後台帳號（全域唯一）的查詢 */
    @Override
    public UserDetails loadUserByUsername(String username) {
        return adminRepository.findByUsername(username)
                .map(UserPrincipal::fromAdmin)
                .orElseThrow(() -> new UsernameNotFoundException("找不到使用者: " + username));
    }
}
