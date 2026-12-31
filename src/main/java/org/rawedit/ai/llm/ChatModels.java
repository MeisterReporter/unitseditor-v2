package org.rawedit.ai.llm;

import org.rawedit.unitseditor.settings.ProgramSettings;

/**
 * Creates the model that is chosen in the settings.
 */
public final class ChatModels {

    private ChatModels() {
    }

    /**
     * @return the model, or {@code null} if none is chosen yet
     */
    public static ChatModel of(ProgramSettings settings) {
        ModelProvider provider = settings.getEnum(ProgramSettings.KEY_AI_PROVIDER, ModelProvider.class);
        String url = settings.getString(ProgramSettings.KEY_AI_PROVIDER_URL);
        String key = settings.getString(ProgramSettings.KEY_AI_API_KEY);
        String model = settings.getString(ProgramSettings.KEY_AI_MODEL_VARIANT);
        int context = settings.getInt(ProgramSettings.KEY_AI_CONTEXT_SIZE);
        boolean chosen = model != null && !model.isBlank();
        return switch (provider) {
            case OLLAMA -> chosen ? new OllamaModel(url, model, context) : null;
            case LOCAL_AI -> new OpenAiModel(url, model, key, context);
            case EXTERNAL -> {
                if (!chosen || key == null || key.isBlank()) yield null;
                // These have room for far more than a conversation here needs
                int large = Math.max(context, 100_000);
                yield switch (settings.getEnum(ProgramSettings.KEY_AI_MODEL, LargeLanguageModels.class)) {
                    case GPT -> new OpenAiModel(OpenAiModel.OPENAI_URL,
                            // Version 2.0 saved names such as "GPT-5 mini"
                            model.toLowerCase().replace(' ', '-'), key, large);
                    case GEMINI -> new OpenAiModel(OpenAiModel.GEMINI_URL, model, key, large);
                    case CLAUDE -> new AnthropicModel(model, key, large);
                    case LOCAL -> new OpenAiModel(url, model, key, context);
                };
            }
        };
    }
}
