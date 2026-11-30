package com.slackish.admin;

import com.slackish.common.CurrentUserResolver;
import com.slackish.user.UserRepository;
import com.slackish.workspace.Workspace;
import com.slackish.workspace.WorkspaceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminControllerExportTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired WorkspaceRepository workspaces;

    @Test
    void exportRequiresAuthentication() throws Exception {
        mvc.perform(get(exportPath()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void exportRejectsWorkspaceMembersAndNonMembers() throws Exception {
        mvc.perform(get(exportPath()).session(session("amy@acme.io")))
                .andExpect(status().isForbidden());
        mvc.perform(get(exportPath()).session(session("bob@globex.io")))
                .andExpect(status().isForbidden());
    }

    @Test
    void exportAllowsWorkspaceAdminsAndOwners() throws Exception {
        mvc.perform(get(exportPath()).session(session("adam@acme.io")))
                .andExpect(status().isOk());
        mvc.perform(get(exportPath()).session(session("alice@acme.io")))
                .andExpect(status().isOk());
    }

    private String exportPath() {
        Long workspaceId = workspaces.findAll().stream()
                .filter(workspace -> workspace.getSlug().equals("acme"))
                .map(Workspace::getId)
                .findFirst()
                .orElseThrow();
        return "/api/admin/workspaces/" + workspaceId + "/export";
    }

    private MockHttpSession session(String email) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(CurrentUserResolver.SESSION_UID, users.findByEmail(email).orElseThrow().getId());
        return session;
    }
}
