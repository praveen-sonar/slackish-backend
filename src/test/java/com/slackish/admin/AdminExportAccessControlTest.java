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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminExportAccessControlTest {

    private static final String EXPORT = "/api/admin/workspaces/{id}/export";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired WorkspaceRepository workspaces;

    @Test
    void deniesAnonymousExport() throws Exception {
        mvc.perform(get(EXPORT, workspace("acme")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deniesTargetWorkspaceMemberExport() throws Exception {
        mvc.perform(get(EXPORT, workspace("acme")).session(session("amy@acme.io")))
                .andExpect(status().isForbidden());
    }

    @Test
    void deniesCrossWorkspaceExport() throws Exception {
        mvc.perform(get(EXPORT, workspace("acme")).session(session("bob@globex.io")))
                .andExpect(status().isForbidden());
    }

    @Test
    void allowsWorkspaceOwnerExport() throws Exception {
        mvc.perform(get(EXPORT, workspace("acme")).session(session("alice@acme.io")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workspace.slug").value("acme"))
                .andExpect(jsonPath("$.memberships").isArray())
                .andExpect(jsonPath("$.channels").isArray())
                .andExpect(jsonPath("$.messages").isArray());
    }

    private MockHttpSession session(String email) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(CurrentUserResolver.SESSION_UID, users.findByEmail(email).orElseThrow().getId());
        return session;
    }

    private Long workspace(String slug) {
        return workspaces.findAll().stream()
                .filter(workspace -> workspace.getSlug().equals(slug))
                .map(Workspace::getId)
                .findFirst()
                .orElseThrow();
    }
}
