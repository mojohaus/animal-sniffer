def log = new File(basedir, 'build.log').text
assert log.contains('Main.java:32: Undefined reference: java.util.concurrent.ConcurrentHashMap')
