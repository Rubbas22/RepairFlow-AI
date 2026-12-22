package com.rubbas.repairflow.activities;

import static org.junit.Assert.*;
import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.rubbas.repairflow.ai.RepairIntentModel;
import org.junit.Test;

public class AssistantSmokeTest {
    @Test public void quickQuestionsUsePackagedModel() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (RepairIntentModel model = new RepairIntentModel(context)) {
            check(model, "What is my repair status?", "repair_status");
            check(model, "Show me the proposed cost", "repair_estimate");
            check(model, "Tell me if my device is ready to collect", "pickup_status");
            assertFalse(model.predict("...").accepted);
        }
    }

    private static void check(RepairIntentModel model, String question, String intent)
            throws Exception {
        assertNull(ConversationReplies.forMessage(question));
        RepairIntentModel.Prediction prediction = model.predict(question);
        assertEquals(intent, prediction.intent);
        assertTrue(question, prediction.accepted);
    }
}
