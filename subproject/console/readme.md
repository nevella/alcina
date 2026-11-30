To launch:
export ALCINA_HOME="/g/alcina"

cd $ALCINA_HOME/framework && mvnd install && cd $ALCINA_HOME/subproject/console && mvn exec:exec

cd $ALCINA_HOME/framework && mvnd install && cd $ALCINA_HOME/subproject/console && mvn -f pom-debug.xml exec:exec

mvn -f pom-debug.xml exec:exec

cd $ALCINA_HOME/subproject/console && mvnd exec:exec
