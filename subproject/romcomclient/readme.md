This maven project is just a container for the romcomclient build (all code is in the servlet project)

To launch:
export ALCINA_HOME="/g/alcina"

cd $ALCINA_HOME/framework && mvnd install && cd $ALCINA_HOME/subproject/romcomclient && mvn exec:exec

cd $ALCINA_HOME/framework && mvnd install && cd $ALCINA_HOME/subproject/console && mvn -f pom-debug.xml exec:exec

mvn -f pom-debug.xml exec:exec

cd $ALCINA_HOME/subproject/console && mvnd exec:exec
