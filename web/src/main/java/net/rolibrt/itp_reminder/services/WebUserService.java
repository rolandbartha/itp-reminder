package net.rolibrt.itp_reminder.services;

import net.rolibrt.itp_reminder.dtos.WebUserSearchDto;
import net.rolibrt.itp_reminder.models.*;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import net.rolibrt.itp_reminder.utils.ListSort;
import org.springframework.data.domain.Sort;

import java.util.Set;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class WebUserService {

    /** The columns the user list may be sorted by. */
    private static final Set<String> SORTABLE = Set.of("id", "username", "email", "locked", "closed");

    private final WebUserRepository webUserRepository;

    @Autowired
    public WebUserService(WebUserRepository webUserRepository) {
        this.webUserRepository = webUserRepository;
    }


    public Page<WebUser> searchDataEntries(WebUserSearchDto search) {
        int safePage = Math.max(0, search.getPage() - 1);
        int safeSize = Math.min(Math.max(search.getSize(), 1), 100);
        Sort sort = ListSort.of(search.getSortBy(), search.getDirection(), SORTABLE);
        Pageable pageable = PageRequest.of(safePage, safeSize, sort);
        return webUserRepository.findAll(WebUserSearchDto.filter(search), pageable);
    }

    public Optional<WebUser> findById(Long id) {
        return webUserRepository.findById(id);
    }

    public WebUser saveUser(WebUser user) {
        return webUserRepository.save(user);
    }

    public void deleteUser(Long id) {
        webUserRepository.deleteById(id);
    }

    public Optional<WebUser> findByUsername(String username) {
        return webUserRepository.findByUsername(username);
    }

    public Optional<WebUser> findByEmail(String email) {
        return webUserRepository.findByEmail(email);
    }
}