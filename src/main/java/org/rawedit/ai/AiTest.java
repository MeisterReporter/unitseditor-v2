package org.rawedit.ai;

import org.rawedit.ai.llm.LanguageModelFactory;
import org.rawedit.ai.llm.LargeLanguageModels;
import org.rawedit.ai.llm.ModelProvider;
import org.rawedit.ai.llm.StreamCallback;
import org.rawedit.ai.llm.model.Ollama;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class AiTest {

    public static void main(String[] args) {
        Ollama.Builder builder = (Ollama.Builder) LanguageModelFactory.of(ModelProvider.OLLAMA, LargeLanguageModels.LOCAL, null);
        assert builder != null;
        Ollama ollama = builder
                // uses streaming
                .enableStreaming(new StreamCallback() {
                    @Override
                    public void onStart() {
                        System.out.println("Streaming gestartet...");
                    }

                    @Override
                    public void onToken(String token) {
                        System.out.print(token);
                    }

                    @Override
                    public void onComplete(String fullResponse) {
                        System.out.println("\n\nStreaming abgeschlossen!");
                        System.out.println("Volle Antwort: " + fullResponse.length() + " Zeichen");
                    }

                    @Override
                    public void onError(Exception e) {
                        System.err.println("Fehler beim Streaming: " + e.getMessage());
                    }
                })
                .build();
        // Test connection
        try {
            System.out.println("Ollama connection: " + ollama.testConnection());
        } catch (IOException e) {
            System.out.println("Ollama connection: false");
        }
        // List models
        List<String> models = new ArrayList<>();
        try {
            models.addAll(ollama.getAvailableModels());
            for (int i = 0; i < models.size(); i++) {
                String model = models.get(i);
                System.out.println((i + 1) + ">" + model);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        // Query model
        Scanner scanner = new Scanner(System.in);
        System.out.println("Which model to use? (1-" + models.size() + "): ");
        int modelIndex = scanner.nextInt() - 1;
        ollama.setModel(models.get(modelIndex));
        scanner.nextLine(); // Consume newline
        System.out.println("Enter your prompt: ");
        String query = scanner.nextLine();
        try {
            System.out.println("> " + query);
            String result = ollama.getTextFromResponse(ollama.query(query));
            System.out.println("-----------------------------------");
            System.out.println(result);
        } catch (IOException e) {
            e.printStackTrace();
        }
        scanner.close();
    }
}
