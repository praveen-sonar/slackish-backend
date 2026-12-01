package com.slackish.channel;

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ChannelDeleteAuthorizationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired WorkspaceRepository workspaces;
    @Autowired ChannelRepository channels;

    @Test
    void rejectsAnOwnerFromAnotherWorkspaceAndLeavesTheChannelIntact() throws Exception {
        Long globexChannel = channel("globex", "general");

        mvc.perform(delete("/api/channels/{channelId}", globexChannel).session(session("alice@acme.io")))
                .andExpect(status().isForbidden());

        assertThat(channels.existsById(globexChannel)).isTrue();
    }

    @Test
    void rejectsWorkspaceMembersWithoutChannelManagementAuthority() throws Exception {
        Long acmeChannel = channel("acme", "general");

        mvc.perform(delete("/api/channels/{channelId}", acmeChannel).session(session("amy@acme.io")))
                .andExpect(status().isForbidden());

        assertThat(channels.existsById(acmeChannel)).isTrue();
    }

    @Test
    void allowsAdminsAndOwnersToDeleteChannelsInTheirWorkspace() throws Exception {
        Long adminChannel = channel("acme", "engineering");
        Long ownerChannel = channel("globex", "secret-projects");

        mvc.perform(delete("/api/channels/{channelId}", adminChannel).session(session("adam@acme.io")))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/channels/{channelId}", ownerChannel).session(session("bob@globex.io")))
                .andExpect(status().isOk());

        assertThat(channels.existsById(adminChannel)).isFalse();
        assertThat(channels.existsById(ownerChannel)).isFalse();
    }

    @Test
    void preservesUnauthenticatedAndMissingChannelResponses() throws Exception {
        Long existingChannel = channel("acme", "general");

        mvc.perform(delete("/api/channels/{channelId}", existingChannel))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/channels/{channelId}", Long.MAX_VALUE).session(session("alice@acme.io")))
                .andExpect(status().isNotFound());

        assertThat(channels.existsById(existingChannel)).isTrue();
    }

    private MockHttpSession session(String email) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(CurrentUserResolver.SESSION_UID, users.findByEmail(email).orElseThrow().getId());
        return session;
    }

    private Long channel(String workspaceSlug, String name) {
        Long workspaceId = workspaces.findAll().stream()
                .filter(workspace -> workspace.getSlug().equals(workspaceSlug))
                .map(Workspace::getId)
                .findFirst()
                .orElseThrow();
        return channels.findByWorkspaceId(workspaceId).stream()
                .filter(channel -> channel.getName().equals(name))
                .map(Channel::getId)
                .findFirst()
                .orElseThrow();
    }
}
