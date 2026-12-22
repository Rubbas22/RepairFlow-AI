package com.rubbas.repairflow.activities;

import static org.junit.Assert.*;
import org.junit.Test;

public class ConversationRepliesTest {
    @Test public void acknowledgementsAndFarewellsAreDistinct() {
        assertEquals("Yes!", ConversationReplies.forMessage(" OK! "));
        assertEquals("Theek ho gaya. Aur koi kaam?", ConversationReplies.forMessage("Thk ha"));
        String farewell = ConversationReplies.forMessage("Bye");
        assertNotNull(farewell);
        assertEquals(farewell, ConversationReplies.forMessage("OK, bye!"));
        assertEquals(farewell, ConversationReplies.forMessage("Goodbye"));
        assertTrue(ConversationReplies.forMessage("Allah Hafiz").startsWith("Allah Hafiz"));
    }

    @Test public void aGreetingDoesNotHideARepairQuestion() {
        assertNull(ConversationReplies.forMessage("Hi, what is my repair status?"));
        assertNull(ConversationReplies.forMessage("OK, mera phone ready hai?"));
        assertEquals("Wa Alaikum Assalam!", ConversationReplies.forMessage("Assalam-o-Alaikum"));
    }
}
