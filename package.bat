jpackage \
  --name JProgressQuest \
  --app-version 1.0.3 \
  --description "Java 23 conversion of Progress Quest" \
  --vendor "GReboute" \
  --runtime-image target/jlink/jprogressquest \
  --module com.jprogressquest/com.JProgressQuest.JProgressQuestApplication \
  --dest target/installer \
  --type msi # Remplacez par exe, dmg, pkg, deb ou rpm selon l'OS
