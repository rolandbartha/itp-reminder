package net.rolibrt.itp_reminder.services;

import net.rolibrt.itp_reminder.dtos.WebUserSearchDto;
import net.rolibrt.itp_reminder.models.*;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import net.rolibrt.itp_reminder.utils.ListPages;
import net.rolibrt.itp_reminder.utils.ListSort;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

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


    /** The page of the search; a page after the last one gives the last page (see ListPages). */
    public Page<WebUser> searchDataEntries(WebUserSearchDto search) {
        Sort sort = ListSort.of(search.getSortBy(), search.getDirection(), SORTABLE);
        Specification<WebUser> filter = WebUserSearchDto.filter(search);
        Page<WebUser> page = ListPages.find(search.getPage(), search.getSize(), sort,
                pageable -> webUserRepository.findAll(filter, pageable));
        if (page.getNumber() + 1 < search.getPage()) {
            // The forms of the list send the page again: the page that is shown
            search.setPage(page.getNumber() + 1);
        }
        return page;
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