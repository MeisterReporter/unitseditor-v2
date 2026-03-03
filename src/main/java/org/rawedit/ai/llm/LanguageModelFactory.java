package org.rawedit.ai.llm;

import org.rawedit.ai.llm.model.Gemini;
import org.rawedit.ai.llm.model.Ollama;
import org.rawedit.unitseditor.settings.ProgramSettings;

public class LanguageModelFactory {

    public static LanguageModel.Builder<?> of(ModelProvider provider, LargeLanguageModels model, String apiKey) {
        if (provider == ModelProvider.EXTERNAL) {
            return switch (model) {
                case GEMINI -> new Gemini.Builder().setApiKey(apiKey);
                // Add other external models here
                default -> null;
            };
        } else if (provider == ModelProvider.OLLAMA) {
            return new Ollama.Builder();
        } else if (provider == ModelProvider.LOCAL_AI) {
            // TODO: Add LocalAI model builder here
        }

        return null;
    }

    public static LanguageModel of(ProgramSettings settings) {
        return of(settings, null);
    }

    public static LanguageModel of(ProgramSettings settings, StreamCallback streamingCallback) {
        ModelProvider provider = settings.getEnum(ProgramSettings.KEY_AI_PROVIDER, ModelProvider.class);
        LargeLanguageModels model;
        try {
            model = settings.getEnum(ProgramSettings.KEY_AI_MODEL, LargeLanguageModels.class);
        } catch (Exception e) {
            model = LargeLanguageModels.GPT;
        }
        LanguageModel.Builder<?> builder = of(provider, model, settings.getString(ProgramSettings.KEY_AI_API_KEY));
        if (builder != null) {
            return switch (provider) {
                case EXTERNAL -> builder.build();
                case OLLAMA -> ((Ollama.Builder) builder)
                        .setModel(settings.getString(ProgramSettings.KEY_AI_MODEL_VARIANT))
                        .enableStreaming(streamingCallback)
                        // TODO: Make Context Size configurable
                        .setOptions(new Ollama.OllamaOptions().contextSize(8 * 1024))
                        .build();
                default -> builder.build();
            };
        }
        return null;
    }
}
