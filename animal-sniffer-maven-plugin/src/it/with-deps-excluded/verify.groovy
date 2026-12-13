def log = new File(basedir, 'build.log').text
assert log.contains('SSOUtils.java:15: Undefined reference: org.apache.commons.codec.binary.Base64')
