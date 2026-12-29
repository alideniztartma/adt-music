# Deneme sürerken raporu ara ara dala koyar (yalnız deneme)
while sleep 45; do [ -f cikti/rapor.txt ] || continue; rm -rf /tmp/c; mkdir /tmp/c; cp cikti/rapor.txt /tmp/c/; (cd /tmp/c; git init -q -b $1; git add -A; git -c user.name=ci -c user.email=ci@users.noreply.github.com commit -qm canli; git push -qf "https://x-access-token:$TK@github.com/$GITHUB_REPOSITORY.git" $1) >/dev/null 2>&1; done
