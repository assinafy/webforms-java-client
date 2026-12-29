# SDK Java Webforms Client da Assinafy

*Português · [Read in English](README.en.md)*

Cliente Java 25 para a [API Assinafy](https://api.assinafy.com.br/v1/docs). Use uma chave de API ou OAuth.
Gerencie login, senhas, MFA e chaves no Assinafy. Novas integrações também podem usar `com.assinafy:assinafy-sdk`.

Consulte a [referência](docs/API_REFERENCE.md), os [exemplos](docs/EXAMPLES.md) e a [instalação](docs/INSTALLATION.md).

## Instalação

O SDK exige Java 25+, Maven 3.9.16–3.x quando usado com Maven e TLS 1.2+.

```xml
<dependency>
    <groupId>com.assinafy</groupId>
    <artifactId>webforms-java-client-sdk</artifactId>
    <version>2.20.0</version>
</dependency>
```

```groovy
implementation 'com.assinafy:webforms-java-client-sdk:2.20.0'
```

Se a versão não estiver no Maven Central, use o [GitHub Packages](docs/INSTALLATION.md#github-packages).

## Configuração do cliente

Crie um cliente thread-safe por credencial/conta e reutilize-o. Guarde credenciais em variáveis de ambiente ou
armazenamento de segredos; o SDK não lê arquivos `.env`.

```java
AssinafyClient client = new AssinafyClient(new AssinafyClientOptions()
    .setApiKey(System.getenv("ASSINAFY_API_KEY"))
    .setAccountId(System.getenv("ASSINAFY_ACCOUNT_ID"))
    .setAcceptLanguage("pt-BR")
    .setMaxRetries(2));
```

A chave de API tem prioridade sobre o bearer token em `https://api.assinafy.com.br/v1`. Apenas leituras
seguras são repetidas em 429/503. Mutações são enviadas uma vez. O SDK retorna modelos tipados,
`PaginatedResult<T>` ou `byte[]`. Consulte códigos de recusa, erros OAuth e limites em `ApiException`.

## Fluxo completo de assinatura

Envie um PDF ou DOC/DOCX/ODT (vira PDF; até 25 MB/2.000 páginas), aguarde os metadados e salve termos opcionais.

```java
DocumentDetails document = client.documents.upload(new File("contrato.pdf"));
document = client.documents.waitUntilReady(document.getId(), 60_000, 2_000);

DocumentContractResult terms = client.contracts.set(document.getId(), new DocumentContractInput()
    .setStatus("active").setCounterpartyName("Empresa Exemplo")
    .setStartDate("2026-11-01").setEndDate("2027-10-31"));
```

Crie ou reutilize o signatário e estime o custo. Guarde uma chave única (`savedKey`) por documento antes
do envio. Reutilize-a apenas para [recuperar uma resposta perdida](docs/API_REFERENCE.md#assignment-create-and-estimate).

```java
Signer signer = client.signers.findOrCreate(
    new CreateSignerPayload("Signatário Exemplo", "signer@example.com"));

SignerRef recipient = SignerRef.of(signer.getId()).setVerificationMethod("Email")
    .setNotificationMethods(List.of("Email")).setStep(1);
var request = new CreateAssignmentPayload().setMethod("virtual").setSigners(List.of(recipient));
CostEstimate estimate = client.assignments.estimateCost(document.getId(), request);
if (!Boolean.TRUE.equals(estimate.getHasSufficientResources())) {
    throw new IllegalStateException(estimate.getBlockingReason());
}
Assignment assignment = client.assignments.create(document.getId(), request, savedKey);
```

Em planos pagos, use `setApprovers` para revisão antes da assinatura e `setAllowHandoff(true)` para transferência única.
Após a verificação, consulte `signerSelf.getWorkflow` e apresente a ação para o papel do participante.
Veja [aprovações, transferências e substituições](docs/EXAMPLES.md#approvals-handoffs-and-replacements).

| Verificação | Notificação | Requisitos |
|---|---|---|
| `Email` | `Email` | Padrão, código de uso único |
| `Whatsapp` | `Whatsapp` | Canal de notificação de plano pago |
| `IdDocumentFaceMatchBasic` | `Email` ou `Whatsapp` | Recurso ativo, CPF e consentimento biométrico explícito |
| `DigitalCertificate` | `Email` ou `Whatsapp` | Recurso ativo, CPF ou CNPJ, `virtual`, signatário sozinho na etapa |

DigitalCertificate usa o certificado ICP-Brasil A1/A3 do signatário no fluxo Web PKI do navegador e produz
PAdES qualificado. Na biometria, `InReview` permite assinar, mas segura a certificação até o workspace aprovar
ou rejeitar a evidência privada. Estime primeiro porque recursos do plano e créditos variam.

As chamadas do signatário usam apenas `signer-access-code`. Antes da verificação, o signatário pode
escolher `en` ou `pt-BR` com `signerSelf.setLanguage`. Neste fluxo virtual por e-mail, solicite o código e o
aceite explícito dos termos. Envie a assinatura somente quando o signatário confirmar que deseja assinar.

```java
client.signerSelf.verifyEmail(codeEnteredBySigner, signerAccessCode);
client.signerSelf.confirmSignerData(document.getId(), signerAccessCode,
    new ConfirmSignerDataPayload().setEmail(signer.getEmail()).setHasAcceptedTerms(termsAccepted));
DocumentDetails signingView = client.signerSelf.getSign(signerAccessCode, null, "require_scroll_to_end", null);
boolean mustScroll = Boolean.TRUE.equals(signingView.getRequireScrollToEnd());
boolean closed = Boolean.TRUE.equals(signingView.getSignerAccessClosed());
if (!closed && termsAccepted && signerConfirmed && (!mustScroll || reachedEnd)) {
    client.assignments.signEntries(signingView.getId(), assignment.getId(), signerAccessCode, List.of(), reachedEnd);
}
```

Antes de enviar, use `setRequireScrollToEnd(true)` para exigir a rolagem e só marque `reachedEnd` quando o
signatário chegar ao fim. Em planos pagos, `setHideSigners(true)` oculta um signatário do outro. Use `setRequireSignatureImage(true)` para exigir uma [imagem de assinatura](docs/EXAMPLES.md#signature-images)
no modo virtual. Em `collect`, envie assinatura, rubrica e [valores dos campos](docs/EXAMPLES.md#field-definitions).
Na biometria, consulte `getIdentityVerification` e obtenha consentimento antes de `startIdentityVerification`.
Aguarde a certificação por webhook ou consulta. Para assinatura qualificada, solicite `pades`.

```java
DocumentDetails current = client.documents.details(document.getId());
if ("certificated".equals(current.getStatus())) {
    byte[] signedPdf = client.documents.download(current.getId(), "certificated");
}
```

Passe `teamId` e a conta a `documents.upload` para restringir o acesso. Documentos herdam a
[equipe do modelo](docs/EXAMPLES.md#teams-and-workspace-identity). Use `teams.moveTemplate` para envios futuros.
Busque com `expand=awaiting_certification` para localizar documentos assinados que aguardam certificação.
Use o código do signatário para [buscar e ler originais](docs/EXAMPLES.md#signer-documents). Se `getReadable()`
for falso, oriente-o a abrir o link do documento. Ative `setSignerEmailFailed(true)` para alertas de falha de entrega.

Em planos compatíveis, o proprietário pode [configurar a retenção](docs/EXAMPLES.md#document-retention)
ou preservar um documento com `client.documents.keep(id)`. Em qualquer plano, restaure documentos ocultos
antes da exclusão definitiva. Desativar a retenção mantém as exclusões agendadas.

## Envelopes e assinatura integrada

`client.envelopes` envia até 20 documentos a até 20 signatários com um convite por signatário. Estime primeiro,
defina `max_total_credits` e use uma chave de idempotência estável para recuperação. Cada documento tem seu certificado.
Para assinar no seu app, cadastre origens HTTPS exatas em `client.embed`, defina `embedded=true` no signatário
e crie uma sessão de iframe de uso único, válida por cinco minutos. Não registre a URL nem troque o token no backend.
Cadastro de origens e criação de sessão exigem API key ou sessão do usuário. Após o encerramento do acesso,
`requestCertifiedCopy` envia um novo link ao contato original da assinatura.
Veja [payloads e fluxos completos](docs/EXAMPLES.md#envelopes-and-embedded-signing).

Agende assignments/envelopes com `schedule` e gerencie-os com `client.scheduledSends`. Observadores, capacidades de
assinatura e histórico de entrega estão nos [payloads](docs/API_REFERENCE.md#scheduled-sends-watchers-and-delivery-history).

## Webhooks assinados

URLs novas ou alteradas precisam usar HTTPS; URLs HTTP legadas continuam disponíveis para consulta/exclusão
exatas. Guarde já o segredo da criação ou da atualização que ativa a assinatura; consultas não o trazem.

```java
WebhookEndpoint endpoint = client.webhooks.createEndpoint(new WebhookEndpointPayload()
    .setUrl("https://example.com/webhooks/assinafy").setEmail("ops@example.com")
    .setEvents(List.of("document_ready", "signer_signed_document")).setSigningEnabled(true));
WebhookVerifier webhookVerifier = new WebhookVerifier(endpoint.secret());
WebhookEvent event = webhookVerifier.verify(webhookId, webhookTimestamp, webhookSignature, rawBody);
```

Verifique o corpo cru antes de confirmar, deduplique por `webhook-id`, responda 2xx rapidamente e processe
depois. Chaves de API/sessões de usuário podem consultar o segredo. Apps OAuth podem rotacioná-lo com
`webhooks:write`; `rotateEndpointSecret(id, true)` mantém a chave anterior por 24 horas, com ambas as assinaturas.

## Conexões OAuth 2.1 de marketplace

Para [workspaces de clientes](docs/EXAMPLES.md#1-start-a-connection), cadastre callbacks HTTPS exatos e use PKCE S256.
Guarde state e verifier por solicitação. Valide o callback e trate recusas antes de trocar o código.

```java
String verifier = OAuthResource.generateCodeVerifier();
String state = OAuthResource.generateState();
String authorizeUrl = client.oauth.authorizationUrl(new OAuthAuthorizationRequest(
    "client-id", "https://example.com/oauth/callback")
    .setScopes(List.of("documents:read", "documents:write", "offline_access"))
    .setState(state).setCodeVerifier(verifier));

if (!storedState.equals(returnedState) || !"https://auth.assinafy.com.br".equals(returnedIss)
        || returnedError != null) {
    throw new IllegalStateException("Invalid OAuth callback");
}
OAuthTokens tokens = client.oauth.exchangeAuthorizationCode(
    "client-id", clientSecret, code, "https://example.com/oauth/callback", storedVerifier);
AssinafyClient asUser = new AssinafyClient(
    new AssinafyClientOptions().setToken(tokens.getAccessToken()));
String workspaceId = asUser.accounts.list().getFirst().getId();
tokenStore.replaceAtomically(workspaceId, tokens);
```

Confira os escopos concedidos. Faça uma renovação por vez em cada workspace. Cada novo refresh token
vale 30 dias. Em caso de resultado incerto, reconecte. Ao desconectar, revogue o refresh token mais recente.

```java
if (disconnectRequested) {
    client.oauth.revoke("client-id", clientSecret, storedRefreshToken, "refresh_token");
} else if (refreshRequired) {
    var rotated = client.oauth.refreshToken("client-id", clientSecret, storedRefreshToken);
    tokenStore.replaceAtomically(workspaceId, rotated);
}
```

## Build e suporte

Execute `./mvnw verify` ou `docker compose run --rm test`. Veja a [geração do Javadoc](docs/INSTALLATION.md),
o [histórico de versões](CHANGELOG.md) e a [licença MIT](LICENSE).
