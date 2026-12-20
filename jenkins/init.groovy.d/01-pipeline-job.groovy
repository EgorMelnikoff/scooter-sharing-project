import hudson.model.Cause
import hudson.model.CauseAction
import hudson.tasks.LogRotator
import jenkins.model.Jenkins
import org.jenkinsci.plugins.scriptsecurity.scripts.ScriptApproval
import org.jenkinsci.plugins.scriptsecurity.scripts.languages.GroovyLanguage
import org.jenkinsci.plugins.workflow.cps.CpsFlowDefinition
import org.jenkinsci.plugins.workflow.job.WorkflowJob
import org.jenkinsci.plugins.workflow.job.properties.DisableConcurrentBuildsJobProperty

String jobName = 'scooter-sharing-pipeline'
String sourceDir = System.getenv('LOCAL_SOURCE_DIR') ?: '/source/project'
File jenkinsfile = new File(sourceDir, 'Jenkinsfile')
if (!jenkinsfile.isFile()) {
    throw new IllegalStateException("Jenkinsfile не найден: ${jenkinsfile.absolutePath}")
}
String pipelineScript = jenkinsfile.getText('UTF-8')

Jenkins jenkins = Jenkins.get()
WorkflowJob job = jenkins.getItemByFullName(jobName, WorkflowJob)

if (job == null) {
    job = jenkins.createProject(WorkflowJob, jobName)
}

job.setDescription('Сборка и развертывание Scooter Sharing Platform из локальной папки проекта')
job.setDefinition(new CpsFlowDefinition(pipelineScript, false))
ScriptApproval.get().preapprove(pipelineScript, GroovyLanguage.get())
job.setLogRotator(new LogRotator(10, 10, 5, 5))
job.addProperty(new DisableConcurrentBuildsJobProperty())
job.save()

Thread.start {
    Thread.sleep(3000)
    if (!job.isBuilding() && !job.isInQueue()) {
        println("Auto-starting ${jobName} on Jenkins startup...")
        jenkins.getQueue().schedule(job, 0, new CauseAction(
                new Cause.RemoteCause('jenkins-startup', 'Automatic rebuild on Jenkins startup')))
    }
}
