Local maven repo

Includes intermediate artifacts - 
alcina/subproject/romcomclient/target/romcomclient-1.0-SNAPSHOT.jar
alcina/framework/gwt-compiler-plugin/target/gwtcompiler-maven-plugin-1.0-SNAPSHOT.jar



 maven - 
 https://stackoverflow.com/questions/26618192/install-local-jar-dependency-as-part-of-the-lifecycle-before-maven-attempts-to
 local deps

mvn org.apache.maven.plugins:maven-install-plugin:2.5.1:install-file \
-DgroupId=cc.alcina.framework \
-DartifactId=barbary-watchservice-2.1-SNAPSHOT.jar \
-Dversion=1.0 \
-Dfile=original/barbary-watchservice-2.1-SNAPSHOT.jar \
-DlocalRepositoryPath=repo

mvn org.apache.maven.plugins:maven-install-plugin:2.5.1:install-file \
-DgroupId=cc.alcina.framework \
-DartifactId=gwt-elemental-2.9.0-pruned.jar \
-Dversion=1.0 \
-Dfile=pruned/gwt-elemental-2.9.0-pruned.jar \
-DlocalRepositoryPath=repo \
-Dpackaging=jar \
-DgeneratePom=true

mvn org.apache.maven.plugins:maven-install-plugin:2.5.1:install-file \
-DgroupId=cc.alcina.framework \
-DartifactId=gwt-dev-2.9.0-pruned.jar \
-Dversion=1.0 \
-Dfile=pruned/gwt-dev-2.9.0-pruned.jar \
-DlocalRepositoryPath=repo \
-Dpackaging=jar \
-DgeneratePom=true

mvn org.apache.maven.plugins:maven-install-plugin:2.5.1:install-file \
-DgroupId=cc.alcina.framework \
-DartifactId=gwt-user-2.9.0-pruned.jar \
-Dversion=1.0 \
-Dfile=pruned/gwt-user-2.9.0-pruned.jar \
-DlocalRepositoryPath=repo \
-Dpackaging=jar \
-DgeneratePom=true

mvn org.apache.maven.plugins:maven-install-plugin:2.5.1:install-file \
-DgroupId=cc.alcina.framework \
-DartifactId=gwt-html5-database.jar \
-Dversion=1.0 \
-Dfile=original/gwt-html5-database.jar \
-DlocalRepositoryPath=repo \
-Dpackaging=jar \
-DgeneratePom=true

mvn org.apache.maven.plugins:maven-install-plugin:2.5.1:install-file \
-DgroupId=cc.alcina.framework \
-DartifactId=gwtx-1.5.2.jar \
-Dversion=1.0 \
-Dfile=original/gwtx-1.5.2.jar \
-DlocalRepositoryPath=repo \
-Dpackaging=jar \
-DgeneratePom=true

mvn org.apache.maven.plugins:maven-install-plugin:2.5.1:install-file \
-DgroupId=cc.alcina.framework \
-DartifactId=validation-api-1.0.0.GA-sources.jar \
-Dversion=1.0 \
-Dfile=original/validation-api-1.0.0.GA-sources.jar \
-DlocalRepositoryPath=repo \
-Dpackaging=jar \
-DgeneratePom=true

mvn org.apache.maven.plugins:maven-install-plugin:2.5.1:install-file \
-DgroupId=cc.alcina.framework \
-DartifactId=romcomclient-1.0-SNAPSHOT.jar \
-Dversion=1.0 \
-Dfile=../../../alcina/subproject/romcomclient/target/romcomclient-1.0-SNAPSHOT.jar \
-DlocalRepositoryPath=repo

mvn org.apache.maven.plugins:maven-install-plugin:2.5.1:install-file \
-DgroupId=cc.alcina.framework \
-DartifactId=gwtcompiler-maven-plugin \
-Dversion=1.0 \
-Dfile=../../../alcina/framework/gwt-compiler-plugin/target/gwtcompiler-maven-plugin-1.0-SNAPSHOT.jar \
-DlocalRepositoryPath=repo

mvn org.apache.maven.plugins:maven-install-plugin:2.5.1:install-file \
-DgroupId=cc.alcina.framework \
-DartifactId=gwt-typemodel-2.9.0.jar \
-Dversion=1.0 \
-Dfile=original/gwt-typemodel-2.9.0.jar \
-DlocalRepositoryPath=repo \
-Dpackaging=jar \
-DgeneratePom=true



TODO - remove gwt-typemodel duplications of gwt-dev