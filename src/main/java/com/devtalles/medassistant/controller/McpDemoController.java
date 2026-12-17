package com.devtalles.medassistant.controller;

import com.devtalles.medassistant.config.ClientResolver;
import com.devtalles.medassistant.dto.ChatRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Sin MCP client no existe el ToolCallbackProvider que se inyecta;
// el controller solo se registra con el cliente MCP habilitado.
@RestController
@RequestMapping("/api/v1/mcp")
@Profile("!aws")
@ConditionalOnProperty(prefix = "spring.ai.mcp.client", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class McpDemoController {

    private final ClientResolver clientResolver;
    private final ToolCallbackProvider mcpTools;

    @PostMapping("/demo")
    public ResponseEntity<String> demo(@Valid @RequestBody ChatRequest request){
        String response = ChatClient.create(clientResolver.resolveModel(request.model()))
                .prompt()
                .user(request.prompt())
                .tools(mcpTools)
                .call()
                .content();
        return ResponseEntity.ok(response);
    }

}