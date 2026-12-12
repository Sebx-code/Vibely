"""Real HTTP lifecycle tests. Only runs against loopback and demo-tinder-e2e emulators."""
import base64, concurrent.futures, json, os, secrets, time, urllib.request, urllib.error
from pathlib import Path
API="http://127.0.0.1:%d" % int(os.environ.get("TINDER_PORT","8082"))
AUTH='http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1'
PROJECT='demo-tinder-e2e'
checks=[]
accounts=[]
def request(url,method='GET',body=None,token=None,raw=False):
    data=body if raw else (json.dumps(body).encode() if body is not None else None)
    headers={'Content-Type':'image/png' if raw else 'application/json'}
    if token: headers['Authorization']='Bearer '+token
    try:
        with urllib.request.urlopen(urllib.request.Request(url,data,headers,method=method),timeout=45) as r:
            payload=r.read();status=r.status
    except urllib.error.HTTPError as e: status=e.code;payload=e.read()
    try: return status,json.loads(payload)
    except (ValueError,UnicodeDecodeError): return status,payload

def api(who,path,method='GET',body=None,raw=False):
    return request(API+path,method,body,who['idToken'],raw)
def check(name,condition,detail=None):
    checks.append({'name':name,'passed':bool(condition)})
    print(('PASS ' if condition else 'FAIL ')+name,flush=True)
    if not condition: raise AssertionError(name+(' '+str(detail)[:350] if detail else ''))
def ok(who,path,method='GET',body=None,expected=200,raw=False):
    status,value=api(who,path,method,body,raw)
    check(method+' '+path,status==expected,{'status':status,'response':value})
    return value

def main():
    status,data=request('http://127.0.0.1:9099/emulator/v1/projects/'+PROJECT+'/config')
    check('Auth emulator reachable',status==200)
    suffix=secrets.token_hex(4)
    for label,gender in [('A','Homme'),('B','Femme')]:
        email=f'e2e-{label.lower()}-{suffix}@example.test';password=secrets.token_urlsafe(18)
        status,account=request(AUTH+'/accounts:signUp?key=demo-key','POST',{'email':email,'password':password,'returnSecureToken':True})
        check('Create auth account '+label,status==200)
        account.update(email=email,password=password,label=label);accounts.append(account)
        ok(account,'/api/users','POST',{'displayName':'Test '+label,'birthDate':'1995-01-01','gender':gender,'interestedIn':['Femme' if gender=='Homme' else 'Homme'],'latitude':4.05,'longitude':9.7,'bio':'Musique et voyages','maxDistanceKm':50},201)
        ok(account,'/api/users/me/interests','PUT',['Musique','Voyages'])
        ok(account,'/api/users/me')
        # Legacy social scenarios use preverified fixtures. The full review journey is tested separately.
        verification_url = f"http://127.0.0.1:8085/v1/projects/{PROJECT}/databases/(default)/documents/student_verifications/{account['localId']}"
        status,_ = request(verification_url, "PATCH", {"fields": {"status": {"stringValue": "APPROVED"}}}, "owner")
        check("Seed verified fixture " + label, status == 200)
        if label=='A':
            check('First account sees no sample profiles',ok(account,'/api/discovery')['profiles']==[])
            check('First account sees no sample conversations',ok(account,'/api/conversations')==[])
    a,b=accounts
    # Credentials stay in an ignored temporary file for the UI/client smoke run only.
    fixture=Path('/tmp/tinder-e2e-accounts.json')
    with os.fdopen(os.open(fixture, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600),'w') as output:
        json.dump([{'email':u['email'],'password':u['password'],'uid':u['localId']} for u in accounts],output)
    for who,other in [(a,b),(b,a)]:
        page=ok(who,'/api/discovery')
        check('Reciprocal discovery '+who['label'],other['localId'] in [p['user']['uid'] for p in page['profiles']])
        public=ok(who,'/api/users/'+other['localId'])
        check('Private profile fields excluded',all(k not in public for k in ['latitude','longitude','birthDate']))
    ok(a,'/api/users/me','PUT',{'interestedIn':['Homme'],'minAge':60,'maxAge':90,'maxDistanceKm':1})
    ok(b,'/api/users/me','PUT',{'latitude':48.8566,'longitude':2.3522})
    for who,other in [(a,b),(b,a)]:
        page=ok(who,'/api/discovery')
        check('Different cities and preferences allow discovery '+who['label'],
              any(p['user']['uid']==other['localId'] and p['distanceKm']>100 for p in page['profiles']))
    ok(b,'/api/users/me','PUT',{'clearLocation':True})
    for who,other in [(a,b),(b,a)]:
        page=ok(who,'/api/discovery')
        check('Missing city allows discovery '+who['label'],
              any(p['user']['uid']==other['localId'] and p.get('distanceKm') is None for p in page['profiles']))
    rec=ok(a,'/api/recommendations','POST',{'question':'musique voyages'})
    check('Recommendation finds B',any(p['user']['uid']==b['localId'] for p in rec['profiles']))
    help=ok(a,'/api/help','POST',{'question':'importer photos'})
    check('Help sources available',bool(help['sources']))
    png=base64.b64decode('iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAEElEQVR4nGPYqeMJRAwQCgAi1gS5CuzTzwAAAABJRU5ErkJggg==')
    photos=[ok(b,f'/api/users/me/photos/upload?displayOrder={i}','POST',png,201,True) for i in range(2)]
    ok(b,'/api/users/me/photos/'+photos[1]['id']+'/primary','PUT')
    profile=ok(b,'/api/users/me')
    check('Primary photo first',profile['photos'][0]['id']==photos[1]['id'])
    check('Photo bytes fetched',api(a,photos[0]['storagePath'])[1]==png)
    ok(b,'/api/users/me/photos/'+photos[1]['id'],'DELETE')
    check('Primary replacement',ok(b,'/api/users/me')['photos'][0]['isPrimary'])
    ok(b,'/api/users/me','PUT',{'isActive':False})
    check('Hidden profile inaccessible',api(a,'/api/users/'+b['localId'])[0]==404)
    check('Hidden photo inaccessible',api(a,photos[0]['storagePath'])[0]==404)
    ok(b,'/api/users/me','PUT',{'isActive':True})
    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        futures=[pool.submit(api,who,'/api/swipes','POST',{'toUserId':other['localId'],'direction':'LIKE'}) for who,other in [(a,b),(b,a)]]
        result=[f.result() for f in futures]
    check('Simultaneous reciprocal likes',all(s==200 or s==201 for s,v in result),result)
    retry=ok(a,'/api/swipes','POST',{'toUserId':b['localId'],'direction':'LIKE'},201)
    check('Swipe retry returns match',retry['matched'])
    ca=ok(a,'/api/conversations');cb=ok(b,'/api/conversations')
    check('Exactly one shared conversation',len(ca)==len(cb)==1 and ca[0]['id']==cb[0]['id'])
    conversation=ca[0]['id'];path='/api/conversations/'+conversation+'/messages'
    message=ok(a,path,'POST',{'content':'Message de test E2E','clientMessageId':'e2e-message-1'},201)
    duplicate=ok(a,path,'POST',{'content':'Message de test E2E','clientMessageId':'e2e-message-1'},201)
    check('Message retry deduplicated',message['id']==duplicate['id'])
    inbox=ok(b,path);check('Recipient sees exactly one message',len(inbox)==1)
    ok(b,path+'/'+message['id']+'/read','PUT')
    check('Sender sees read receipt',ok(a,path)[0]['readAt'] is not None)
    status,_=api(a,path,'POST',{'content':'Different text','clientMessageId':'e2e-message-1'})
    check('Conflicting retry is a client error',status in (400,409),status)
    ok(b,path,'POST',{'content':'Réponse de test','clientMessageId':'e2e-reply-1'},201)
    ok(a,'/api/reports','POST',{'reportedId':b['localId'],'reason':'Test E2E uniquement'},201)
    # Pause before destructive cleanup when requested, to allow a separate UI exercise.
    if os.getenv('E2E_PAUSE')=='1':
        print('FIXTURES_READY /tmp/tinder-e2e-accounts.json',flush=True)
        while not Path('/tmp/tinder-e2e-continue').exists(): time.sleep(1)
    ok(a,'/api/matches/'+ca[0]['matchId']+'/unmatch','PUT')
    check('Unmatch prevents messages',api(b,path)[0] in (403,409))
    ok(a,'/api/blocks','POST',{'blockedId':b['localId']},201)
    for who,other in [(a,b),(b,a)]:
        check('Blocked profile '+who['label'],api(who,'/api/users/'+other['localId'])[0]==404)
    check('Blocked photo denied',api(a,photos[0]['storagePath'])[0]==404)
    for who in accounts:
        ok(who,'/api/users/me','DELETE')
        # Admin SDK 9.12 always checks user existence in emulator mode, even with
        # checkRevoked=false. The deleted user's token therefore cannot retry here.
        check('Emulator rejects deleted identity on retry',api(who,'/api/users/me','DELETE')[0]==401)
        status,job=request('http://127.0.0.1:8085/v1/projects/'+PROJECT+'/databases/(default)/documents/account_deletions/'+who['localId'])
        check('Deletion completed',status==200 and job.get('fields',{}).get('complete',{}).get('booleanValue') is True)
        check('Old token rejected',api(who,'/api/users/me')[0] in (401,409))
        status,_=request(AUTH+'/accounts:signInWithPassword?key=demo-key','POST',{'email':who['email'],'password':who['password'],'returnSecureToken':True})
        check('Deleted auth account cannot sign in',status==400)
    check('Uploaded files removed',not any(Path('/tmp/tinder-e2e-photos').glob('*')))
    for collection in ['users','user_photos','user_interests','swipes','matches','conversations','messages','blocks','reports','subscriptions','interaction_pairs']:
        status,data=request('http://127.0.0.1:8085/v1/projects/'+PROJECT+'/databases/(default)/documents/'+collection)
        check('No orphan documents: '+collection,status==200 and not data.get('documents'),status)

    fixture.unlink(missing_ok=True)
    Path('/tmp/tinder-e2e-continue').unlink(missing_ok=True)

completed=False
try:
    main()
    completed=True
finally:
    Path('tests/e2e/latest-results.json').write_text(json.dumps({'environment':'local Firebase emulators, demo-tinder-e2e','checks':checks,'passed':completed and all(c['passed'] for c in checks)},indent=2))
