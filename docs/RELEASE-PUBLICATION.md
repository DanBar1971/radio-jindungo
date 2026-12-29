# Publicação de uma atualização Radio Jindungo

O workflow **Publish verified Android release** permite publicar um APK já compilado e assinado sem editar a release manualmente nem repetir a compilação.

1. Confirma que a versão tem release em rascunho, APK individual e os dois ficheiros de verificação.
2. Confirma a autorização de distribuição da integração musical e testa o candidato no equipamento. Estes requisitos não são substituídos pelos testes CI.
3. No GitHub, abre Actions → Publish verified Android release → Run workflow (branch main).
4. Indica a tag exata (por exemplo v0.3.15) e assinala as três confirmações apenas se forem verdadeiras. As notas PT-PT são opcionais.
5. O workflow verifica a origem na main, os três workflows bem-sucedidos, o SHA-256, a assinatura permanente, o pacote, o versionCode superior ao último APK público e os assets existentes. Só então publica o rascunho e confirma releases/latest e o endereço do APK.
6. Com o workflow bem-sucedido, confirma a deteção no RJ UPDATE e instala através da aplicação. Testa o autorádio com o carro estacionado.

O workflow não corre automaticamente quando há uma compilação ou um merge. Se uma verificação falhar antes da publicação, mantém o rascunho. Se a verificação final falhar após a publicação, inspeciona a release; não repitas a publicação automaticamente. As proteções do ambiente release mantêm-se. Não são necessárias alterações à chave de assinatura.

O conector GitHub atual não disponibiliza workflow_dispatch; o operador autorizado inicia o workflow na interface GitHub. Este fluxo evita editar cada release, mas não elimina a aprovação humana.
